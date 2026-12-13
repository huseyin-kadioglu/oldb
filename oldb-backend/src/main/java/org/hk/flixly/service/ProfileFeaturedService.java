package org.hk.flixly.service;

import org.hk.flixly.model.FeaturedBookDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.ProfileFeaturedBookEntity;
import org.hk.flixly.model.entity.UserBookMapEntity;
import org.hk.flixly.model.enums.BookActivityStatus;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.ProfileFeaturedBookRepository;
import org.hk.flixly.repository.UserBookMapRepository;
import org.hk.flixly.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class ProfileFeaturedService {

    public static final int MAX_BOOKS = 4;

    private final ProfileFeaturedBookRepository featuredRepository;
    private final UserRepository userRepository;
    private final UserBookMapRepository bookMapRepository;
    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;

    public ProfileFeaturedService(
            ProfileFeaturedBookRepository featuredRepository,
            UserRepository userRepository,
            UserBookMapRepository bookMapRepository,
            BookRepository bookRepository,
            AuthorRepository authorRepository) {
        this.featuredRepository = featuredRepository;
        this.userRepository = userRepository;
        this.bookMapRepository = bookMapRepository;
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
    }

    @Transactional(readOnly = true)
    public List<FeaturedBookDto> listForUser(Long userId) {
        List<ProfileFeaturedBookEntity> rows =
                featuredRepository.findByUserIdOrderByPositionAscIdAsc(userId);
        return toDtos(rows.stream().map(ProfileFeaturedBookEntity::getBookId).toList());
    }

    @Transactional(readOnly = true)
    public List<FeaturedBookDto> readBooks(UserDetails userDetails, String query) {
        UserEntity user = requireUser(userDetails);
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<FeaturedBookDto> books = toDtos(new ArrayList<>(readBookIds(user.getId()))).stream()
                .sorted(Comparator.comparing(
                        book -> book.getTitle() == null ? "" : book.getTitle(),
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (needle.isEmpty()) {
            return books;
        }
        return books.stream()
                .filter(book -> contains(book.getTitle(), needle) || contains(book.getAuthorName(), needle))
                .toList();
    }

    @Transactional
    public List<FeaturedBookDto> replace(UserDetails userDetails, List<Long> bookIds) {
        UserEntity user = requireUser(userDetails);
        List<Long> ordered = normalize(bookIds);
        Set<Long> readable = readBookIds(user.getId());
        for (Long bookId : ordered) {
            if (!bookRepository.existsById(bookId) || !readable.contains(bookId)) {
                throw new IllegalArgumentException("Yalnızca okuduğun kitapları seçebilirsin.");
            }
        }

        List<ProfileFeaturedBookEntity> existing =
                featuredRepository.findByUserIdOrderByPositionAscIdAsc(user.getId());
        Map<Long, ProfileFeaturedBookEntity> byBook = new HashMap<>();
        for (ProfileFeaturedBookEntity row : existing) {
            byBook.put(row.getBookId(), row);
        }

        List<ProfileFeaturedBookEntity> toSave = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            Long bookId = ordered.get(i);
            ProfileFeaturedBookEntity row = byBook.remove(bookId);
            if (row == null) {
                row = ProfileFeaturedBookEntity.builder()
                        .userId(user.getId())
                        .bookId(bookId)
                        .position(i)
                        .build();
            } else {
                row.setPosition(i);
            }
            toSave.add(row);
        }
        if (!byBook.isEmpty()) {
            featuredRepository.deleteAll(byBook.values());
        }
        if (!toSave.isEmpty()) {
            featuredRepository.saveAll(toSave);
        }
        featuredRepository.flush();
        return toDtos(ordered);
    }

    private List<Long> normalize(List<Long> bookIds) {
        if (bookIds == null) {
            return List.of();
        }
        List<Long> raw = bookIds.stream().filter(Objects::nonNull).toList();
        if (raw.size() != new HashSet<>(raw).size()) {
            throw new IllegalArgumentException("Aynı kitap birden fazla seçilemez.");
        }
        if (raw.size() > MAX_BOOKS) {
            throw new IllegalArgumentException("En fazla " + MAX_BOOKS + " kitap seçebilirsin.");
        }
        return raw;
    }

    private Set<Long> readBookIds(Long userId) {
        Set<Long> ids = new HashSet<>();
        for (UserBookMapEntity map : bookMapRepository.findByUserId(userId)) {
            if (BookActivityStatus.READ.equals(map.getStatus())
                    || BookActivityStatus.COMPLETED.equals(map.getStatus())) {
                if (map.getBookId() != null) {
                    ids.add(map.getBookId());
                }
            }
        }
        return ids;
    }

    private List<FeaturedBookDto> toDtos(List<Long> bookIds) {
        if (bookIds.isEmpty()) {
            return List.of();
        }
        Map<Long, BookEntity> books = new HashMap<>();
        for (BookEntity book : bookRepository.findAllById(bookIds)) {
            books.put(book.getId(), book);
        }
        Set<Long> authorIds = new HashSet<>();
        for (BookEntity book : books.values()) {
            if (book.getAuthorId() != null) {
                authorIds.add(book.getAuthorId());
            }
        }
        Map<Long, AuthorEntity> authors = new HashMap<>();
        for (AuthorEntity author : authorRepository.findAllById(authorIds)) {
            authors.put(author.getId(), author);
        }
        List<FeaturedBookDto> out = new ArrayList<>();
        for (Long bookId : bookIds) {
            BookEntity book = books.get(bookId);
            if (book == null) {
                continue;
            }
            AuthorEntity author = book.getAuthorId() != null ? authors.get(book.getAuthorId()) : null;
            out.add(FeaturedBookDto.builder()
                    .id(book.getId())
                    .title(book.getTitle())
                    .authorName(author != null ? author.getName() : null)
                    .coverUrl(book.getCoverUrl())
                    .build());
        }
        return out;
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private UserEntity requireUser(UserDetails userDetails) {
        if (userDetails == null) {
            throw new IllegalArgumentException("Giriş gerekli");
        }
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı"));
    }
}
