package org.hk.flixly.service;

import org.hk.flixly.model.ContentReportDto;
import org.hk.flixly.model.CreateReportRequest;
import org.hk.flixly.model.ResolveReportRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.CommentEntity;
import org.hk.flixly.model.entity.ContentReportEntity;
import org.hk.flixly.model.entity.ModerationLogEntity;
import org.hk.flixly.model.enums.ReportReason;
import org.hk.flixly.model.enums.ReportStatus;
import org.hk.flixly.model.enums.ReportTargetType;
import org.hk.flixly.model.enums.UserRole;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.CommentLikeRepository;
import org.hk.flixly.repository.CommentRepository;
import org.hk.flixly.repository.ContentReportRepository;
import org.hk.flixly.repository.ModerationLogRepository;
import org.hk.flixly.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class ContentReportService {

    private final ContentReportRepository reportRepository;
    private final ModerationLogRepository moderationLogRepository;
    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;
    private final BookRepository bookRepository;
    private final UserRepository userRepository;
    private final ContentFilter contentFilter;

    public ContentReportService(
            ContentReportRepository reportRepository,
            ModerationLogRepository moderationLogRepository,
            CommentRepository commentRepository,
            CommentLikeRepository commentLikeRepository,
            BookRepository bookRepository,
            UserRepository userRepository,
            ContentFilter contentFilter) {
        this.reportRepository = reportRepository;
        this.moderationLogRepository = moderationLogRepository;
        this.commentRepository = commentRepository;
        this.commentLikeRepository = commentLikeRepository;
        this.bookRepository = bookRepository;
        this.userRepository = userRepository;
        this.contentFilter = contentFilter;
    }

    @Transactional
    public ContentReportDto create(UserDetails principal, CreateReportRequest request) {
        UserEntity reporter = requireUser(principal);
        ReportTargetType targetType = ReportTargetType.from(request.getTargetType());
        ReportReason reason = ReportReason.from(request.getReason());
        if (request.getTargetId() == null) {
            throw new IllegalArgumentException("Hedef gerekli");
        }
        String details = request.getDetails() == null ? null : request.getDetails().trim();
        if (details != null && details.length() > 500) {
            throw new IllegalArgumentException("Açıklama çok uzun");
        }
        if (details != null) {
            contentFilter.validateUserText(details, "Şikâyet açıklaması");
        }

        if (reportRepository.existsByReporterIdAndTargetTypeAndTargetIdAndActiveKey(
                reporter.getId(), targetType.name(), request.getTargetId(), "PENDING")) {
            throw new IllegalArgumentException("Bu içerik için zaten bekleyen bir şikâyetin var.");
        }

        ContentReportEntity.ContentReportEntityBuilder builder = ContentReportEntity.builder()
                .reporterId(reporter.getId())
                .targetType(targetType.name())
                .targetId(request.getTargetId())
                .reason(reason.name())
                .details(details)
                .status(ReportStatus.PENDING.name())
                .activeKey("PENDING");

        if (targetType == ReportTargetType.COMMENT) {
            CommentEntity comment = commentRepository.findById(request.getTargetId())
                    .orElseThrow(() -> new IllegalArgumentException("Yorum bulunamadı"));
            if (comment.getUserId().equals(reporter.getId())) {
                throw new IllegalArgumentException("Kendi yorumunu şikâyet edemezsin");
            }
            UserEntity author = userRepository.findById(comment.getUserId().intValue()).orElse(null);
            builder.reportedUserId(comment.getUserId())
                    .reportedUsername(author != null ? author.getProfilName() : null)
                    .contentSnapshot(comment.getBody())
                    .contentContext(comment.getTargetType() + " yorumu");
            if (CommentService.BOOK.equals(comment.getTargetType())) {
                builder.relatedBookId(comment.getTargetId());
                bookRepository.findById(comment.getTargetId()).ifPresent(book ->
                        builder.relatedBookTitle(book.getTitle()));
            }
        } else {
            UserEntity reported = userRepository.findById(request.getTargetId().intValue())
                    .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı"));
            if (reported.getId().equals(reporter.getId())) {
                throw new IllegalArgumentException("Kendini şikâyet edemezsin");
            }
            builder.reportedUserId(reported.getId())
                    .reportedUsername(reported.getProfilName())
                    .contentSnapshot(reported.getBio())
                    .contentContext("Kullanıcı profili");
        }

        ContentReportEntity saved = reportRepository.save(builder.build());
        return toDto(saved, false);
    }

    @Transactional(readOnly = true)
    public List<ContentReportDto> listPending() {
        return reportRepository.findByStatusOrderByCreatedAtAsc(ReportStatus.PENDING.name()).stream()
                .map(r -> toDto(r, true))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ContentReportDto> listByStatus(String status) {
        ReportStatus parsed = ReportStatus.from(status);
        return reportRepository.findByStatusOrderByCreatedAtDesc(parsed.name()).stream()
                .map(r -> toDto(r, true))
                .toList();
    }

    @Transactional
    public ContentReportDto resolve(UserDetails principal, Long reportId, ResolveReportRequest request) {
        UserEntity actor = requireStaff(principal);
        ContentReportEntity report = reportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("Şikâyet bulunamadı"));
        if (!ReportStatus.PENDING.name().equals(report.getStatus())) {
            throw new IllegalArgumentException("Şikâyet zaten sonuçlandırılmış");
        }
        String action = request == null || request.getAction() == null
                ? ""
                : request.getAction().trim().toUpperCase(Locale.ROOT);
        String note = request == null || request.getNote() == null ? null : request.getNote().trim();
        if (note != null && note.length() > 500) {
            throw new IllegalArgumentException("Not çok uzun");
        }

        ReportStatus next;
        switch (action) {
            case "REJECT" -> next = ReportStatus.REJECTED;
            case "RESOLVE" -> next = ReportStatus.RESOLVED;
            case "REMOVE_CONTENT" -> {
                next = ReportStatus.CONTENT_REMOVED;
                if (ReportTargetType.COMMENT.name().equals(report.getTargetType())) {
                    removeComment(report.getTargetId());
                }
            }
            default -> throw new IllegalArgumentException("Geçersiz moderasyon işlemi");
        }

        report.setStatus(next.name());
        report.setActiveKey(String.valueOf(report.getId()));
        report.setResolvedByUserId(actor.getId());
        report.setResolvedAt(LocalDateTime.now());
        report.setResolutionNote(note);
        reportRepository.save(report);

        moderationLogRepository.save(ModerationLogEntity.builder()
                .actorUserId(actor.getId())
                .action(action)
                .targetType(report.getTargetType())
                .targetId(report.getTargetId())
                .reportId(report.getId())
                .note(note)
                .build());

        return toDto(report, true);
    }

    @Transactional
    public void staffDeleteComment(UserDetails principal, Long commentId, String note) {
        UserEntity actor = requireStaff(principal);
        CommentEntity comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new IllegalArgumentException("Yorum bulunamadı"));
        removeComment(commentId);
        moderationLogRepository.save(ModerationLogEntity.builder()
                .actorUserId(actor.getId())
                .action("REMOVE_CONTENT")
                .targetType(ReportTargetType.COMMENT.name())
                .targetId(commentId)
                .note(note)
                .build());
        // Close open reports against this comment
        reportRepository.findByStatusOrderByCreatedAtAsc(ReportStatus.PENDING.name()).stream()
                .filter(r -> ReportTargetType.COMMENT.name().equals(r.getTargetType())
                        && commentId.equals(r.getTargetId()))
                .forEach(r -> {
                    r.setStatus(ReportStatus.CONTENT_REMOVED.name());
                    r.setActiveKey(String.valueOf(r.getId()));
                    r.setResolvedByUserId(actor.getId());
                    r.setResolvedAt(LocalDateTime.now());
                    r.setResolutionNote(note != null ? note : "Staff removed content");
                    reportRepository.save(r);
                });
    }

    private void removeComment(Long commentId) {
        commentLikeRepository.deleteByCommentId(commentId);
        commentRepository.deleteById(commentId);
    }

    private ContentReportDto toDto(ContentReportEntity r, boolean includeReporter) {
        ReportReason reason = ReportReason.from(r.getReason());
        ContentReportDto.ContentReportDtoBuilder b = ContentReportDto.builder()
                .id(r.getId())
                .targetType(r.getTargetType())
                .targetId(r.getTargetId())
                .reportedUserId(r.getReportedUserId())
                .reportedUsername(r.getReportedUsername())
                .reason(r.getReason())
                .reasonLabel(reason.labelTr())
                .details(r.getDetails())
                .status(r.getStatus())
                .contentSnapshot(r.getContentSnapshot())
                .contentContext(r.getContentContext())
                .relatedBookId(r.getRelatedBookId())
                .relatedBookTitle(r.getRelatedBookTitle())
                .createdAt(r.getCreatedAt())
                .resolvedByUserId(r.getResolvedByUserId())
                .resolvedAt(r.getResolvedAt())
                .resolutionNote(r.getResolutionNote());
        if (r.getResolvedByUserId() != null) {
            userRepository.findById(r.getResolvedByUserId().intValue())
                    .ifPresent(u -> b.resolvedByUsername(u.getProfilName()));
        }
        if (includeReporter) {
            b.reporterId(r.getReporterId());
            userRepository.findById(r.getReporterId().intValue())
                    .ifPresent(u -> b.reporterUsername(u.getProfilName()));
        }
        return b.build();
    }

    private UserEntity requireUser(UserDetails userDetails) {
        if (userDetails == null) {
            throw new IllegalArgumentException("Giriş gerekli");
        }
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("Kullanıcı bulunamadı"));
    }

    private UserEntity requireStaff(UserDetails userDetails) {
        UserEntity user = requireUser(userDetails);
        if (!UserRole.isStaff(user.getRole())) {
            throw new IllegalArgumentException("Yetkin yok");
        }
        return user;
    }
}
