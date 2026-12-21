package org.hk.flixly.service;

import jakarta.persistence.EntityManager;
import org.hk.flixly.model.CommunityBookDto;
import org.hk.flixly.model.EditorialShelfDto;
import org.hk.flixly.model.EditorialShelfItemDto;
import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.EditorialShelfEntity;
import org.hk.flixly.model.entity.EditorialShelfItemEntity;
import org.hk.flixly.model.enums.EditorialShelfPlacement;
import org.hk.flixly.model.enums.EditorialShelfStatus;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.EditorialShelfItemRepository;
import org.hk.flixly.repository.EditorialShelfRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class EditorialShelfService {

    private final EditorialShelfRepository shelfRepository;
    private final EditorialShelfItemRepository itemRepository;
    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final EntityManager entityManager;

    public EditorialShelfService(
            EditorialShelfRepository shelfRepository,
            EditorialShelfItemRepository itemRepository,
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            EntityManager entityManager) {
        this.shelfRepository = shelfRepository;
        this.itemRepository = itemRepository;
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.entityManager = entityManager;
    }

    public List<EditorialShelfDto> listAll() {
        return shelfRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(e -> toDto(e, false))
                .toList();
    }

    public EditorialShelfDto get(Long id) {
        return toDto(require(id), true);
    }

    @Transactional
    public EditorialShelfDto create(EditorialShelfDto dto, String actor) {
        validateMeta(dto);
        EditorialShelfEntity entity = EditorialShelfEntity.builder()
                .title(dto.getTitle().trim())
                .description(blankToNull(dto.getDescription()))
                .sortOrder(dto.getSortOrder())
                .startsOn(dto.getStartsOn())
                .endsOn(dto.getEndsOn())
                .status(EditorialShelfStatus.DRAFT)
                .placement(EditorialShelfPlacement.normalize(dto.getPlacement()))
                .collectionUrl(normalizeCollectionUrl(dto.getCollectionUrl()))
                .createdBy(actor)
                .updatedBy(actor)
                .build();
        EditorialShelfEntity saved = shelfRepository.save(entity);
        if (dto.getItems() != null && !dto.getItems().isEmpty()) {
            replaceItems(saved.getId(), dto.getItems());
        }
        return toDto(saved, true);
    }

    @Transactional
    public EditorialShelfDto update(Long id, EditorialShelfDto dto, String actor) {
        EditorialShelfEntity entity = require(id);
        validateMeta(dto);
        entity.setTitle(dto.getTitle().trim());
        entity.setDescription(blankToNull(dto.getDescription()));
        entity.setSortOrder(dto.getSortOrder());
        entity.setStartsOn(dto.getStartsOn());
        entity.setEndsOn(dto.getEndsOn());
        entity.setCollectionUrl(normalizeCollectionUrl(dto.getCollectionUrl()));
        if (dto.getPlacement() != null && !dto.getPlacement().isBlank()) {
            entity.setPlacement(EditorialShelfPlacement.normalize(dto.getPlacement()));
        } else if (entity.getPlacement() == null || entity.getPlacement().isBlank()) {
            entity.setPlacement(EditorialShelfPlacement.BOTH);
        }
        if (dto.getStatus() != null && EditorialShelfStatus.isValid(dto.getStatus())
                && !EditorialShelfStatus.PUBLISHED.equals(dto.getStatus())) {
            entity.setStatus(dto.getStatus());
        }
        entity.setUpdatedBy(actor);
        EditorialShelfEntity saved = shelfRepository.save(entity);
        // Metadata saves must not wipe books. Item order is stored through PUT /{id}/items.
        return toDto(saved, true);
    }

    @Transactional
    public EditorialShelfDto replaceItems(Long shelfId, List<EditorialShelfItemDto> items, String actor) {
        EditorialShelfEntity entity = require(shelfId);
        replaceItems(shelfId, items != null ? items : List.of());
        entity.setUpdatedBy(actor);
        shelfRepository.save(entity);
        return toDto(entity, true);
    }

    @Transactional
    public EditorialShelfDto publish(Long id, String actor) {
        EditorialShelfEntity entity = require(id);
        List<EditorialShelfItemEntity> items = itemRepository.findByShelfIdOrderByPositionAsc(id);
        if (items.isEmpty()) {
            throw new IllegalStateException("Boş raf yayınlanamaz.");
        }
        List<Long> missing = findMissingBookIds(items.stream().map(EditorialShelfItemEntity::getBookId).toList());
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Katalogda olmayan kitap ID'leri var: " + missing);
        }
        entity.setStatus(EditorialShelfStatus.PUBLISHED);
        entity.setUpdatedBy(actor);
        return toDto(shelfRepository.save(entity), true);
    }

    @Transactional
    public EditorialShelfDto unpublish(Long id, String actor) {
        EditorialShelfEntity entity = require(id);
        entity.setStatus(EditorialShelfStatus.INACTIVE);
        entity.setUpdatedBy(actor);
        return toDto(shelfRepository.save(entity), true);
    }

    @Transactional
    public void delete(Long id) {
        if (!shelfRepository.existsById(id)) {
            throw new IllegalArgumentException("Raf bulunamadı: " + id);
        }
        itemRepository.deleteByShelfId(id);
        shelfRepository.deleteById(id);
    }

    public List<EditorialShelfDto> publishedHomeShelves() {
        return publishedShelves(EditorialShelfPlacement::showsOnHome);
    }

    public List<EditorialShelfDto> publishedDiscoverShelves() {
        return publishedShelves(EditorialShelfPlacement::showsOnDiscover);
    }

    public EditorialShelfDto publishedPublicShelf(Long id) {
        EditorialShelfEntity entity = require(id);
        if (!EditorialShelfStatus.PUBLISHED.equals(entity.getStatus()) || !inWindow(entity, LocalDate.now())) {
            throw new IllegalArgumentException("Koleksiyon bulunamadı: " + id);
        }
        EditorialShelfDto dto = toDto(entity, true);
        if (dto.getBooks() == null || dto.getBooks().isEmpty()) {
            throw new IllegalArgumentException("Koleksiyon bulunamadı: " + id);
        }
        return dto;
    }

    private List<EditorialShelfDto> publishedShelves(java.util.function.Predicate<String> placement) {
        LocalDate today = LocalDate.now();
        List<EditorialShelfDto> result = new ArrayList<>();
        for (EditorialShelfEntity entity : shelfRepository.findByStatusOrderBySortOrderAscIdAsc(
                EditorialShelfStatus.PUBLISHED)) {
            if (!inWindow(entity, today)) continue;
            if (!placement.test(entity.getPlacement())) continue;
            EditorialShelfDto dto = toDto(entity, true);
            if (dto.getBooks() == null || dto.getBooks().isEmpty()) continue;
            result.add(dto);
        }
        return result;
    }

    public List<Map<String, Object>> searchCatalog(String query) {
        String q = query == null ? "" : query.trim();
        if (q.length() < 2) {
            return List.of();
        }
        List<BookEntity> books = new ArrayList<>(
                bookRepository.findTop20ByTitleContainingIgnoreCaseOrderByTitleAsc(q));
        String digits = q.replaceAll("[^0-9Xx]", "");
        if (digits.length() >= 10) {
            for (BookEntity match : bookRepository.findByNormalizedIsbn(digits, null)) {
                boolean exists = books.stream().anyMatch(book -> book.getId().equals(match.getId()));
                if (!exists) {
                    books.add(match);
                }
            }
        }
        if (books.size() > 20) {
            books = books.subList(0, 20);
        }
        Map<Long, AuthorEntity> authors = loadAuthors(books);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (BookEntity book : books) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", book.getId());
            row.put("title", book.getTitle());
            row.put("coverUrl", book.getCoverUrl());
            row.put("isbn", book.getIsbn());
            AuthorEntity author = book.getAuthorId() == null ? null : authors.get(book.getAuthorId());
            row.put("authorName", author != null ? author.getName() : null);
            rows.add(row);
        }
        return rows;
    }

    static boolean inWindow(EditorialShelfEntity entity, LocalDate today) {
        if (entity.getStartsOn() != null && today.isBefore(entity.getStartsOn())) return false;
        if (entity.getEndsOn() != null && today.isAfter(entity.getEndsOn())) return false;
        return true;
    }

    private void replaceItems(Long shelfId, List<EditorialShelfItemDto> items) {
        itemRepository.deleteByShelfId(shelfId);
        itemRepository.flush();
        entityManager.clear();
        Set<Integer> positions = new HashSet<>();
        Set<Long> bookIds = new HashSet<>();
        int fallback = 1;
        for (EditorialShelfItemDto item : items) {
            if (item == null || item.getBookId() == null) {
                throw new IllegalArgumentException("Kitap ID zorunludur.");
            }
            int position = item.getPosition() > 0 ? item.getPosition() : fallback;
            fallback = Math.max(fallback, position) + 1;
            if (!positions.add(position)) {
                throw new IllegalArgumentException("Tekrarlayan sıra: " + position);
            }
            if (!bookIds.add(item.getBookId())) {
                throw new IllegalArgumentException("Tekrarlayan kitap ID: " + item.getBookId());
            }
            itemRepository.save(EditorialShelfItemEntity.builder()
                    .shelfId(shelfId)
                    .bookId(item.getBookId())
                    .position(position)
                    .build());
        }
    }

    private EditorialShelfDto toDto(EditorialShelfEntity entity, boolean includeItems) {
        List<EditorialShelfItemEntity> items = includeItems
                ? itemRepository.findByShelfIdOrderByPositionAsc(entity.getId())
                : List.of();
        Map<Long, BookEntity> books = includeItems
                ? bookRepository.findAllById(items.stream().map(EditorialShelfItemEntity::getBookId).toList())
                    .stream().collect(Collectors.toMap(BookEntity::getId, Function.identity(), (a, b) -> a))
                : Map.of();
        Map<Long, AuthorEntity> authors = loadAuthors(new ArrayList<>(books.values()));
        List<EditorialShelfItemDto> itemDtos = new ArrayList<>();
        List<CommunityBookDto> bookDtos = new ArrayList<>();
        for (EditorialShelfItemEntity item : items) {
            BookEntity book = books.get(item.getBookId());
            AuthorEntity author = book != null && book.getAuthorId() != null
                    ? authors.get(book.getAuthorId()) : null;
            itemDtos.add(EditorialShelfItemDto.builder()
                    .id(item.getId())
                    .bookId(item.getBookId())
                    .position(item.getPosition())
                    .title(book != null ? book.getTitle() : null)
                    .authorName(author != null ? author.getName() : null)
                    .coverUrl(book != null ? book.getCoverUrl() : null)
                    .build());
            if (book != null) {
                bookDtos.add(CommunityBookDto.builder()
                        .id(book.getId())
                        .title(book.getTitle())
                        .originalTitle(book.getOriginalTitle())
                        .coverUrl(book.getCoverUrl())
                        .authorId(book.getAuthorId())
                        .authorName(author != null ? author.getName() : null)
                        .publicationYear(book.getPublicationYear())
                        .pageCount(book.getPageCount())
                        .build());
            }
        }
        long count = includeItems ? items.size() : itemRepository.countByShelfId(entity.getId());
        return EditorialShelfDto.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .description(entity.getDescription())
                .sortOrder(entity.getSortOrder())
                .startsOn(entity.getStartsOn())
                .endsOn(entity.getEndsOn())
                .status(entity.getStatus())
                .placement(EditorialShelfPlacement.stored(entity.getPlacement()))
                .collectionUrl(entity.getCollectionUrl())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .itemCount((int) count)
                .items(itemDtos)
                .books(bookDtos)
                .build();
    }

    private Map<Long, AuthorEntity> loadAuthors(List<BookEntity> books) {
        Set<Long> ids = books.stream()
                .map(BookEntity::getAuthorId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) return Map.of();
        return authorRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(AuthorEntity::getId, Function.identity(), (a, b) -> a));
    }

    private List<Long> findMissingBookIds(List<Long> ids) {
        Set<Long> found = bookRepository.findAllById(ids).stream()
                .map(BookEntity::getId)
                .collect(Collectors.toSet());
        return ids.stream().filter(id -> !found.contains(id)).toList();
    }

    private EditorialShelfEntity require(Long id) {
        return shelfRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Raf bulunamadı: " + id));
    }

    private void validateMeta(EditorialShelfDto dto) {
        if (dto == null) throw new IllegalArgumentException("Raf gövdesi zorunlu.");
        if (dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new IllegalArgumentException("Başlık zorunlu.");
        }
        if (dto.getStartsOn() != null && dto.getEndsOn() != null && dto.getEndsOn().isBefore(dto.getStartsOn())) {
            throw new IllegalArgumentException("Bitiş tarihi başlangıçtan önce olamaz.");
        }
        if (dto.getStatus() != null && !dto.getStatus().isBlank()
                && !EditorialShelfStatus.isValid(dto.getStatus().trim().toUpperCase())) {
            throw new IllegalArgumentException("Durum DRAFT, PUBLISHED veya INACTIVE olmalı.");
        }
        if (dto.getPlacement() != null && !dto.getPlacement().isBlank()) {
            EditorialShelfPlacement.normalize(dto.getPlacement());
        }
    }

    private String normalizeCollectionUrl(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim();
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (Exception e) {
            throw new IllegalArgumentException("Koleksiyon URL geçersiz.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
            throw new IllegalArgumentException("Koleksiyon URL yalnızca doğrulanmış HTTPS olabilir.");
        }
        return uri.toString();
    }

    private static String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
