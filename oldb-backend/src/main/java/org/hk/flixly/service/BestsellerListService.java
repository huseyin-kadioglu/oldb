package org.hk.flixly.service;

import org.hk.flixly.model.BestsellerListDto;
import org.hk.flixly.model.BestsellerListItemDto;
import org.hk.flixly.model.RankedBookDto;
import org.hk.flixly.model.RankedShelfDto;
import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BestsellerListEntity;
import org.hk.flixly.model.entity.BestsellerListItemEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.enums.BestsellerListStatus;
import org.hk.flixly.model.enums.BestsellerListType;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BestsellerListItemRepository;
import org.hk.flixly.repository.BestsellerListRepository;
import org.hk.flixly.repository.BookRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BestsellerListService {

    private final BestsellerListRepository listRepository;
    private final BestsellerListItemRepository itemRepository;
    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final EntityManager entityManager;

    public BestsellerListService(
            BestsellerListRepository listRepository,
            BestsellerListItemRepository itemRepository,
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            EntityManager entityManager) {
        this.listRepository = listRepository;
        this.itemRepository = itemRepository;
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.entityManager = entityManager;
    }

    public List<BestsellerListDto> listAll() {
        return listRepository.findAllByOrderByUpdatedAtDesc().stream()
                .map(e -> toDto(e, false))
                .toList();
    }

    public BestsellerListDto get(Long id) {
        BestsellerListEntity entity = listRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Liste bulunamadı: " + id));
        return toDto(entity, true);
    }

    @Transactional
    public BestsellerListDto create(BestsellerListDto dto, String actor) {
        validateMeta(dto);
        BestsellerListEntity entity = BestsellerListEntity.builder()
                .listType(dto.getListType().trim().toUpperCase())
                .title(dto.getTitle().trim())
                .sourceName(dto.getSourceName().trim())
                .sourceUrl(blankToNull(dto.getSourceUrl()))
                .periodStart(dto.getPeriodStart())
                .periodEnd(dto.getPeriodEnd())
                .status(BestsellerListStatus.DRAFT)
                .createdBy(actor)
                .updatedBy(actor)
                .build();
        BestsellerListEntity saved = listRepository.save(entity);
        if (dto.getItems() != null && !dto.getItems().isEmpty()) {
            replaceItems(saved.getId(), dto.getItems());
        }
        return toDto(saved, true);
    }

    @Transactional
    public BestsellerListDto update(Long id, BestsellerListDto dto, String actor) {
        BestsellerListEntity entity = listRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Liste bulunamadı: " + id));
        validateMeta(dto);
        entity.setListType(dto.getListType().trim().toUpperCase());
        entity.setTitle(dto.getTitle().trim());
        entity.setSourceName(dto.getSourceName().trim());
        entity.setSourceUrl(blankToNull(dto.getSourceUrl()));
        entity.setPeriodStart(dto.getPeriodStart());
        entity.setPeriodEnd(dto.getPeriodEnd());
        if (dto.getStatus() != null && BestsellerListStatus.isValid(dto.getStatus())) {
            // publishing requires items — enforced in publish()
            if (BestsellerListStatus.DRAFT.equals(dto.getStatus())) {
                entity.setStatus(BestsellerListStatus.DRAFT);
            }
        }
        entity.setUpdatedBy(actor);
        BestsellerListEntity saved = listRepository.save(entity);
        if (dto.getItems() != null) {
            replaceItems(saved.getId(), dto.getItems());
        }
        return toDto(saved, true);
    }

    @Transactional
    public BestsellerListDto replaceItems(Long listId, List<BestsellerListItemDto> items, String actor) {
        BestsellerListEntity entity = listRepository.findById(listId)
                .orElseThrow(() -> new IllegalArgumentException("Liste bulunamadı: " + listId));
        replaceItems(listId, items != null ? items : List.of());
        entity.setUpdatedBy(actor);
        listRepository.save(entity);
        return toDto(entity, true);
    }

    @Transactional
    public BestsellerListDto publish(Long id, String actor) {
        BestsellerListEntity entity = listRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Liste bulunamadı: " + id));
        List<BestsellerListItemEntity> items = itemRepository.findByListIdOrderByRankPositionAsc(id);
        if (items.isEmpty()) {
            throw new IllegalStateException("Boş liste yayınlanamaz.");
        }
        List<Long> missing = findMissingBookIds(items.stream().map(BestsellerListItemEntity::getBookId).toList());
        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                    "Katalogda olmayan kitap ID'leri var: " + missing + ". Önce kataloğa ekleyin.");
        }
        // Unpublish other published lists of same type (one live list per type)
        listRepository.findByListTypeOrderByUpdatedAtDesc(entity.getListType()).stream()
                .filter(other -> BestsellerListStatus.PUBLISHED.equals(other.getStatus())
                        && !other.getId().equals(id))
                .forEach(other -> {
                    other.setStatus(BestsellerListStatus.DRAFT);
                    other.setUpdatedBy(actor);
                    listRepository.save(other);
                });
        entity.setStatus(BestsellerListStatus.PUBLISHED);
        entity.setUpdatedBy(actor);
        return toDto(listRepository.save(entity), true);
    }

    @Transactional
    public BestsellerListDto unpublish(Long id, String actor) {
        BestsellerListEntity entity = listRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Liste bulunamadı: " + id));
        entity.setStatus(BestsellerListStatus.DRAFT);
        entity.setUpdatedBy(actor);
        return toDto(listRepository.save(entity), true);
    }

    @Transactional
    public void delete(Long id) {
        if (!listRepository.existsById(id)) {
            throw new IllegalArgumentException("Liste bulunamadı: " + id);
        }
        itemRepository.deleteByListId(id);
        listRepository.deleteById(id);
    }

    /** Public shelf: latest published list for type, or null if none / empty. */
    public RankedShelfDto publishedShelf(String listType) {
        if (!BestsellerListType.isValid(listType)) {
            return null;
        }
        return listRepository
                .findFirstByListTypeAndStatusOrderByPeriodEndDescUpdatedAtDesc(
                        listType, BestsellerListStatus.PUBLISHED)
                .filter(entity -> entity.getPeriodEnd() == null
                        || !entity.getPeriodEnd().isBefore(LocalDate.now()))
                .map(this::toPublicShelf)
                .orElse(null);
    }

    public Map<String, Object> missingBooksReport(Long listId) {
        BestsellerListEntity entity = listRepository.findById(listId)
                .orElseThrow(() -> new IllegalArgumentException("Liste bulunamadı: " + listId));
        List<BestsellerListItemEntity> items = itemRepository.findByListIdOrderByRankPositionAsc(listId);
        List<Long> ids = items.stream().map(BestsellerListItemEntity::getBookId).toList();
        List<Long> missing = findMissingBookIds(ids);
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("listId", listId);
        report.put("title", entity.getTitle());
        report.put("missingBookIds", missing);
        report.put("missingCount", missing.size());
        report.put("note", "Eksik kitapları Admin → Katalog Import (Open Library) veya Catalog Editor ile ekleyin.");
        report.put("importPath", "/admin/import");
        return report;
    }

    private RankedShelfDto toPublicShelf(BestsellerListEntity entity) {
        List<BestsellerListItemEntity> items = itemRepository.findByListIdOrderByRankPositionAsc(entity.getId());
        if (items.isEmpty()) {
            return null;
        }
        Set<Long> bookIds = items.stream().map(BestsellerListItemEntity::getBookId).collect(Collectors.toSet());
        Map<Long, BookEntity> books = bookRepository.findAllById(bookIds).stream()
                .collect(Collectors.toMap(BookEntity::getId, b -> b));
        Map<Long, String> authors = loadAuthorNames(books.values().stream()
                .map(BookEntity::getAuthorId).filter(Objects::nonNull).collect(Collectors.toSet()));

        List<RankedBookDto> ranked = new ArrayList<>();
        for (BestsellerListItemEntity item : items) {
            BookEntity book = books.get(item.getBookId());
            if (book == null) {
                continue; // never fabricate; skip missing silently on public shelf
            }
            ranked.add(RankedBookDto.builder()
                    .rank(item.getRankPosition())
                    .id(book.getId())
                    .title(book.getTitle())
                    .coverUrl(book.getCoverUrl())
                    .authorId(book.getAuthorId())
                    .authorName(book.getAuthorId() != null ? authors.get(book.getAuthorId()) : null)
                    .publicationYear(book.getPublicationYear())
                    .build());
        }
        if (ranked.isEmpty()) {
            return null;
        }
        return RankedShelfDto.builder()
                .kind("BESTSELLER")
                .period(entity.getListType())
                .listId(entity.getId())
                .title(entity.getTitle())
                .sourceName(entity.getSourceName())
                .sourceUrl(entity.getSourceUrl())
                .rankingMethod("MANUAL_CURATED")
                .sourceKind(sourceKind(entity.getSourceName()))
                .periodStart(entity.getPeriodStart())
                .periodEnd(entity.getPeriodEnd())
                .updatedAt(entity.getUpdatedAt())
                .items(ranked)
                .build();
    }

    static String sourceKind(String sourceName) {
        if (sourceName == null || sourceName.isBlank()) {
            return "SINGLE";
        }
        String value = sourceName.toLowerCase();
        if (value.contains("/") || value.contains(",") || value.contains("&") || value.contains(" ve ")) {
            return "MULTI";
        }
        return "SINGLE";
    }

    private void replaceItems(Long listId, List<BestsellerListItemDto> items) {
        itemRepository.deleteByListId(listId);
        itemRepository.flush();
        entityManager.clear();
        Set<Integer> ranks = new HashSet<>();
        Set<Long> bookIds = new HashSet<>();
        for (BestsellerListItemDto item : items) {
            if (item == null || item.getBookId() == null) {
                throw new IllegalArgumentException("Kitap ID zorunludur.");
            }
            if (item.getRank() < 1) {
                throw new IllegalArgumentException("Sıra 1'den başlamalıdır.");
            }
            if (!ranks.add(item.getRank())) {
                throw new IllegalArgumentException("Tekrarlayan sıra: " + item.getRank());
            }
            if (!bookIds.add(item.getBookId())) {
                throw new IllegalArgumentException("Tekrarlayan kitap ID: " + item.getBookId());
            }
            // Do not invent ranks for gaps — admin supplies real ranks only
            itemRepository.save(BestsellerListItemEntity.builder()
                    .listId(listId)
                    .bookId(item.getBookId())
                    .rankPosition(item.getRank())
                    .build());
        }
    }

    private void validateMeta(BestsellerListDto dto) {
        if (dto == null) throw new IllegalArgumentException("Liste gövdesi zorunlu.");
        if (dto.getListType() == null || !BestsellerListType.isValid(dto.getListType().trim().toUpperCase())) {
            throw new IllegalArgumentException("listType WEEKLY veya MONTHLY olmalı.");
        }
        if (dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new IllegalArgumentException("Başlık zorunlu.");
        }
        if (dto.getSourceName() == null || dto.getSourceName().isBlank()) {
            throw new IllegalArgumentException("Kaynak adı zorunlu.");
        }
        if (dto.getPeriodStart() == null || dto.getPeriodEnd() == null) {
            throw new IllegalArgumentException("Başlangıç ve bitiş tarihi zorunlu.");
        }
        if (dto.getPeriodEnd().isBefore(dto.getPeriodStart())) {
            throw new IllegalArgumentException("Bitiş tarihi başlangıçtan önce olamaz.");
        }
        if (dto.getSourceUrl() != null && !dto.getSourceUrl().isBlank()) {
            String url = dto.getSourceUrl().trim();
            if (!(url.startsWith("https://") || url.startsWith("http://"))) {
                throw new IllegalArgumentException("Kaynak URL http(s) olmalı.");
            }
        }
    }

    private BestsellerListDto toDto(BestsellerListEntity entity, boolean withItems) {
        List<BestsellerListItemDto> itemDtos = new ArrayList<>();
        List<Long> missing = new ArrayList<>();
        if (withItems) {
            List<BestsellerListItemEntity> items = itemRepository.findByListIdOrderByRankPositionAsc(entity.getId());
            Set<Long> ids = items.stream().map(BestsellerListItemEntity::getBookId).collect(Collectors.toSet());
            Map<Long, BookEntity> books = bookRepository.findAllById(ids).stream()
                    .collect(Collectors.toMap(BookEntity::getId, b -> b));
            Map<Long, String> authors = loadAuthorNames(books.values().stream()
                    .map(BookEntity::getAuthorId).filter(Objects::nonNull).collect(Collectors.toSet()));
            for (BestsellerListItemEntity item : items) {
                BookEntity book = books.get(item.getBookId());
                boolean isMissing = book == null;
                if (isMissing) missing.add(item.getBookId());
                itemDtos.add(BestsellerListItemDto.builder()
                        .bookId(item.getBookId())
                        .rank(item.getRankPosition())
                        .title(book != null ? book.getTitle() : null)
                        .authorName(book != null && book.getAuthorId() != null
                                ? authors.get(book.getAuthorId()) : null)
                        .coverUrl(book != null ? book.getCoverUrl() : null)
                        .missing(isMissing)
                        .build());
            }
        }
        return BestsellerListDto.builder()
                .id(entity.getId())
                .listType(entity.getListType())
                .title(entity.getTitle())
                .sourceName(entity.getSourceName())
                .sourceUrl(entity.getSourceUrl())
                .periodStart(entity.getPeriodStart())
                .periodEnd(entity.getPeriodEnd())
                .status(entity.getStatus())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .itemCount(withItems ? itemDtos.size() : (int) itemRepository.countByListId(entity.getId()))
                .items(itemDtos)
                .missingBookIds(missing)
                .build();
    }

    private List<Long> findMissingBookIds(List<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) return List.of();
        Set<Long> existing = bookRepository.findAllById(bookIds).stream()
                .map(BookEntity::getId).collect(Collectors.toSet());
        return bookIds.stream().filter(id -> !existing.contains(id)).distinct().toList();
    }

    private Map<Long, String> loadAuthorNames(Set<Long> authorIds) {
        if (authorIds == null || authorIds.isEmpty()) return Map.of();
        return authorRepository.findAllById(authorIds).stream()
                .collect(Collectors.toMap(AuthorEntity::getId, AuthorEntity::getName));
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
