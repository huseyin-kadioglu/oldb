package org.hk.flixly.service;

import org.hk.flixly.model.AdminDashboardDto;
import org.hk.flixly.model.enums.BestsellerListType;
import org.hk.flixly.repository.AuthorApprovalRepository;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BestsellerListRepository;
import org.hk.flixly.repository.BookApprovalRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.BookStoreLinkRepository;
import org.hk.flixly.repository.ContentReportRepository;
import org.hk.flixly.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.stream.StreamSupport;

@Service
public class AdminDashboardService {

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final BookStoreLinkRepository storeLinkRepository;
    private final BookApprovalRepository bookApprovalRepository;
    private final AuthorApprovalRepository authorApprovalRepository;
    private final ContentReportRepository contentReportRepository;
    private final UserRepository userRepository;
    private final BestsellerListRepository bestsellerListRepository;

    public AdminDashboardService(
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            BookStoreLinkRepository storeLinkRepository,
            BookApprovalRepository bookApprovalRepository,
            AuthorApprovalRepository authorApprovalRepository,
            ContentReportRepository contentReportRepository,
            UserRepository userRepository,
            BestsellerListRepository bestsellerListRepository
    ) {
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.storeLinkRepository = storeLinkRepository;
        this.bookApprovalRepository = bookApprovalRepository;
        this.authorApprovalRepository = authorApprovalRepository;
        this.contentReportRepository = contentReportRepository;
        this.userRepository = userRepository;
        this.bestsellerListRepository = bestsellerListRepository;
    }

    public AdminDashboardDto getOverview() {
        long pendingAvatars = StreamSupport.stream(userRepository.findAll().spliterator(), false)
                .filter(u -> u.getPendingAvatarUrl() != null && !u.getPendingAvatarUrl().isBlank())
                .count();
        long weeklyLists = bestsellerListRepository.findAllByOrderByUpdatedAtDesc().stream()
                .filter(l -> BestsellerListType.WEEKLY.equalsIgnoreCase(String.valueOf(l.getListType())))
                .count();

        return AdminDashboardDto.builder()
                .bookCount(bookRepository.count())
                .authorCount(authorRepository.count())
                .missingCoverCount(bookRepository.countMissingCovers())
                .booksWithStoreLinks(storeLinkRepository.countDistinctActiveBookIds())
                .pendingBookApprovals(bookApprovalRepository.countByStatusIgnoreCase("PENDING"))
                .pendingAuthorApprovals(authorApprovalRepository.countByStatusIgnoreCase("PENDING"))
                .pendingAvatarApprovals(pendingAvatars)
                .openReports(contentReportRepository.countByStatus("PENDING"))
                .weeklyBestsellerLists(weeklyLists)
                .storeLinkCount(storeLinkRepository.count())
                .build();
    }
}
