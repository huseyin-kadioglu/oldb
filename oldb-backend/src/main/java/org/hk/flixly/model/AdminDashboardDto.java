package org.hk.flixly.model;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class AdminDashboardDto {
    long bookCount;
    long authorCount;
    long missingCoverCount;
    long booksWithStoreLinks;
    long pendingBookApprovals;
    long pendingAuthorApprovals;
    long pendingAvatarApprovals;
    long openReports;
    long weeklyBestsellerLists;
    long storeLinkCount;
}
