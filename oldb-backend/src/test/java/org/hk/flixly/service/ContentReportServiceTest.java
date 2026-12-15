package org.hk.flixly.service;

import org.hk.flixly.model.CreateReportRequest;
import org.hk.flixly.model.ResolveReportRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.CommentEntity;
import org.hk.flixly.model.entity.ContentReportEntity;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.CommentLikeRepository;
import org.hk.flixly.repository.CommentRepository;
import org.hk.flixly.repository.ContentReportRepository;
import org.hk.flixly.repository.ModerationLogRepository;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentReportServiceTest {

    @Mock ContentReportRepository reportRepository;
    @Mock ModerationLogRepository moderationLogRepository;
    @Mock CommentRepository commentRepository;
    @Mock CommentLikeRepository commentLikeRepository;
    @Mock BookRepository bookRepository;
    @Mock UserRepository userRepository;
    ContentFilter contentFilter = new ContentFilter();

    ContentReportService service;

    @BeforeEach
    void setUp() {
        service = new ContentReportService(
                reportRepository,
                moderationLogRepository,
                commentRepository,
                commentLikeRepository,
                bookRepository,
                userRepository,
                contentFilter
        );
    }

    @Test
    void createCommentReportHidesReporterFromDto() {
        UserEntity reporter = UserEntity.builder().id(1L).email("a@a.com").username("alice").role("USER").build();
        UserEntity author = UserEntity.builder().id(2L).email("b@b.com").username("bob").role("USER").build();
        CommentEntity comment = CommentEntity.builder()
                .id(9L).userId(2L).targetType("BOOK").targetId(5L).body("kötü yorum").spoiler(false).likeCount(0)
                .build();
        when(userRepository.findByEmail("a@a.com")).thenReturn(Optional.of(reporter));
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetIdAndActiveKey(1L, "COMMENT", 9L, "PENDING"))
                .thenReturn(false);
        when(commentRepository.findById(9L)).thenReturn(Optional.of(comment));
        when(userRepository.findById(2)).thenReturn(Optional.of(author));
        when(bookRepository.findById(5L)).thenReturn(Optional.empty());
        when(reportRepository.save(any())).thenAnswer(inv -> {
            ContentReportEntity e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });

        CreateReportRequest req = new CreateReportRequest();
        req.setTargetType("COMMENT");
        req.setTargetId(9L);
        req.setReason("ABUSE");

        var dto = service.create(reporter, req);
        assertNull(dto.getReporterId());
        assertNull(dto.getReporterUsername());
        assertEquals("bob", dto.getReportedUsername());
        assertEquals("PENDING", dto.getStatus());
    }

    @Test
    void duplicatePendingReportRejected() {
        UserEntity reporter = UserEntity.builder().id(1L).email("a@a.com").username("alice").role("USER").build();
        when(userRepository.findByEmail("a@a.com")).thenReturn(Optional.of(reporter));
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetIdAndActiveKey(1L, "USER", 2L, "PENDING"))
                .thenReturn(true);
        CreateReportRequest req = new CreateReportRequest();
        req.setTargetType("USER");
        req.setTargetId(2L);
        req.setReason("SPAM");
        assertThrows(IllegalArgumentException.class, () -> service.create(reporter, req));
    }

    @Test
    void staffCanRejectReport() {
        UserEntity mod = UserEntity.builder().id(3L).email("m@m.com").username("mod").role("MODERATOR").build();
        ContentReportEntity report = ContentReportEntity.builder()
                .id(7L).reporterId(1L).targetType("COMMENT").targetId(9L).reason("SPAM")
                .status("PENDING").activeKey("PENDING").build();
        when(userRepository.findByEmail("m@m.com")).thenReturn(Optional.of(mod));
        when(reportRepository.findById(7L)).thenReturn(Optional.of(report));
        when(reportRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ResolveReportRequest body = new ResolveReportRequest();
        body.setAction("REJECT");
        body.setNote("yetersiz");

        var dto = service.resolve(mod, 7L, body);
        assertEquals("REJECTED", dto.getStatus());
        ArgumentCaptor<ContentReportEntity> captor = ArgumentCaptor.forClass(ContentReportEntity.class);
        verify(reportRepository).save(captor.capture());
        assertEquals("7", captor.getValue().getActiveKey());
        verify(moderationLogRepository).save(any());
    }
}
