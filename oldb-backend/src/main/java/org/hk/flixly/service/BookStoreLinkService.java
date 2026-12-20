package org.hk.flixly.service;

import org.hk.flixly.model.BookStoreLinkDto;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.BookStoreLinkEntity;
import org.hk.flixly.model.enums.StoreCode;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.BookStoreLinkRepository;
import org.hk.flixly.service.catalog.StoreLinkUrlValidator;
import org.hk.flixly.service.catalog.StorePriceFetcher;
import org.hk.flixly.service.catalog.StorePriceParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class BookStoreLinkService {

    private static final int PRICE_CACHE_HOURS = 6;
    private static final int PRICE_MISS_RETRY_MINUTES = 20;

    private final BookStoreLinkRepository linkRepository;
    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final StoreLinkUrlValidator urlValidator;
    private final StorePriceFetcher priceFetcher;

    @Value("${catalog.store.affiliate-disclosure-enabled:false}")
    private boolean affiliateDisclosureEnabled;

    public BookStoreLinkService(
            BookStoreLinkRepository linkRepository,
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            StoreLinkUrlValidator urlValidator,
            StorePriceFetcher priceFetcher) {
        this.linkRepository = linkRepository;
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.urlValidator = urlValidator;
        this.priceFetcher = priceFetcher;
    }

    /**
     * Books missing one or more store links. missingStore=AMAZON_TR|KITAPYURDU|ANY|BOTH.
     */
    public List<Map<String, Object>> listStoreLinkGaps(String missingStore, int limit) {
        String filter = missingStore == null || missingStore.isBlank()
                ? "ANY"
                : missingStore.trim().toUpperCase();
        int capped = Math.max(1, Math.min(limit <= 0 ? 100 : limit, 300));
        Set<Long> amazon = new HashSet<>(linkRepository.findActiveBookIdsByStoreCode(StoreCode.AMAZON_TR));
        Set<Long> kitapyurdu = new HashSet<>(linkRepository.findActiveBookIdsByStoreCode(StoreCode.KITAPYURDU));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (BookEntity book : bookRepository.findAll()) {
            boolean hasAmazon = amazon.contains(book.getId());
            boolean hasKy = kitapyurdu.contains(book.getId());
            boolean match = switch (filter) {
                case StoreCode.AMAZON_TR -> !hasAmazon;
                case StoreCode.KITAPYURDU -> !hasKy;
                case "BOTH" -> !hasAmazon && !hasKy;
                default -> !hasAmazon || !hasKy;
            };
            if (!match) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("bookId", book.getId());
            row.put("title", book.getTitle());
            row.put("isbn", book.getIsbn());
            row.put("coverUrl", book.getCoverUrl());
            row.put("hasAmazonTr", hasAmazon);
            row.put("hasKitapyurdu", hasKy);
            row.put("authorName", book.getAuthorId() == null
                    ? null
                    : authorRepository.findById(book.getAuthorId()).map(a -> a.getName()).orElse(null));
            rows.add(row);
            if (rows.size() >= capped) break;
        }
        return rows;
    }

    public List<BookStoreLinkDto> listForBookAdmin(Long bookId) {
        ensureBookExists(bookId);
        return linkRepository.findByBookIdOrderByStoreCodeAsc(bookId).stream()
                .map(this::toDto)
                .toList();
    }

    /** Public: only active links. Refreshes stale store prices from the verified product page. */
    @Transactional
    public List<BookStoreLinkDto> listActiveForBook(Long bookId) {
        if (bookId == null || !bookRepository.existsById(bookId)) {
            return List.of();
        }
        List<BookStoreLinkEntity> links = linkRepository.findByBookIdAndActiveTrueOrderByStoreCodeAsc(bookId);
        for (BookStoreLinkEntity link : links) {
            refreshPriceIfStale(link);
        }
        return links.stream().map(this::toDto).toList();
    }

    @Transactional
    public BookStoreLinkDto upsert(Long bookId, BookStoreLinkDto dto, String actor) {
        ensureBookExists(bookId);
        String store = StoreCode.normalize(dto.getStoreCode());
        if (!StoreCode.isValid(store)) {
            throw new IllegalArgumentException("Desteklenmeyen mağaza.");
        }
        String url = urlValidator.validateAndNormalize(store, dto.getProductUrl());
        String isbn = normalizeOptionalIsbn(dto.getIsbn(), bookId);

        BookStoreLinkEntity entity = linkRepository.findByBookIdAndStoreCode(bookId, store)
                .orElseGet(() -> BookStoreLinkEntity.builder()
                        .bookId(bookId)
                        .storeCode(store)
                        .createdBy(actor)
                        .build());
        entity.setProductUrl(url);
        entity.setIsbn(isbn);
        entity.setActive(dto.isActive());
        entity.setUpdatedBy(actor);
        if (entity.getCreatedBy() == null) {
            entity.setCreatedBy(actor);
        }
        return toDto(linkRepository.save(entity));
    }

    @Transactional
    public BookStoreLinkDto update(Long linkId, BookStoreLinkDto dto, String actor) {
        BookStoreLinkEntity entity = linkRepository.findById(linkId)
                .orElseThrow(() -> new IllegalArgumentException("Bağlantı bulunamadı: " + linkId));
        String store = dto.getStoreCode() != null
                ? StoreCode.normalize(dto.getStoreCode())
                : entity.getStoreCode();
        if (!StoreCode.isValid(store)) {
            throw new IllegalArgumentException("Desteklenmeyen mağaza.");
        }
        if (!store.equals(entity.getStoreCode())) {
            linkRepository.findByBookIdAndStoreCode(entity.getBookId(), store).ifPresent(other -> {
                if (!other.getId().equals(linkId)) {
                    throw new IllegalStateException("Bu mağaza için bağlantı zaten var.");
                }
            });
            entity.setStoreCode(store);
        }
        if (dto.getProductUrl() != null) {
            entity.setProductUrl(urlValidator.validateAndNormalize(store, dto.getProductUrl()));
        }
        if (dto.getIsbn() != null) {
            entity.setIsbn(normalizeOptionalIsbn(dto.getIsbn(), entity.getBookId()));
        }
        entity.setActive(dto.isActive());
        entity.setUpdatedBy(actor);
        return toDto(linkRepository.save(entity));
    }

    @Transactional
    public void delete(Long linkId) {
        if (!linkRepository.existsById(linkId)) {
            throw new IllegalArgumentException("Bağlantı bulunamadı: " + linkId);
        }
        linkRepository.deleteById(linkId);
    }

    private String normalizeOptionalIsbn(String raw, Long bookId) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String digits = CatalogGenreCatalog.normalizeIsbn(raw);
        if (digits.length() != 10 && digits.length() != 13) {
            throw new IllegalArgumentException("ISBN 10 veya 13 haneli olmalıdır.");
        }
        // Soft check: if book has an ISBN, warn via mismatch only when both set and differ
        BookEntity book = bookRepository.findById(bookId).orElse(null);
        if (book != null && book.getIsbn() != null && !book.getIsbn().isBlank()) {
            String bookIsbn = CatalogGenreCatalog.normalizeIsbn(book.getIsbn());
            if (!bookIsbn.isEmpty() && !bookIsbn.equals(digits)) {
                // Allowed: edition-specific ISBN may differ from work-level catalog ISBN
            }
        }
        return digits;
    }

    private void ensureBookExists(Long bookId) {
        if (bookId == null || !bookRepository.existsById(bookId)) {
            throw new IllegalArgumentException("Kitap bulunamadı: " + bookId);
        }
    }

    private BookStoreLinkDto toDto(BookStoreLinkEntity entity) {
        return BookStoreLinkDto.builder()
                .id(entity.getId())
                .bookId(entity.getBookId())
                .storeCode(entity.getStoreCode())
                .storeName(urlValidator.displayName(entity.getStoreCode()))
                .productUrl(entity.getProductUrl())
                .isbn(entity.getIsbn())
                .asin(urlValidator.extractAsin(entity.getStoreCode(), entity.getProductUrl()))
                .secondaryText(secondaryTextFor(entity.getIsbn()))
                .active(entity.isActive())
                .affiliateDisclosure(affiliateDisclosureEnabled)
                .priceAmount(entity.getPriceAmount())
                .priceCurrency(entity.getPriceCurrency())
                .build();
    }

    private void refreshPriceIfStale(BookStoreLinkEntity link) {
        LocalDateTime fetchedAt = link.getPriceFetchedAt();
        if (fetchedAt != null) {
            LocalDateTime staleBefore = link.getPriceAmount() != null
                    ? LocalDateTime.now().minusHours(PRICE_CACHE_HOURS)
                    : LocalDateTime.now().minusMinutes(PRICE_MISS_RETRY_MINUTES);
            if (fetchedAt.isAfter(staleBefore)) {
                return;
            }
        }
        StorePriceParser.ParsedPrice parsed = priceFetcher.fetch(link.getStoreCode(), link.getProductUrl());
        link.setPriceFetchedAt(LocalDateTime.now());
        if (parsed != null) {
            link.setPriceAmount(parsed.amount());
            link.setPriceCurrency(parsed.currency());
        }
        linkRepository.save(link);
    }

    /** Only known ISBN — never invent publisher/edition labels. */
    static String secondaryTextFor(String isbn) {
        if (isbn == null) {
            return null;
        }
        String trimmed = isbn.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return "ISBN " + trimmed;
    }
}
