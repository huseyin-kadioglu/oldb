package org.hk.flixly.model;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class GroupedActivityPageDto {
    private List<GroupedActivityDto> items;
    private int page;
    private int size;
    private boolean hasMore;
    /** Takip edilen kimse yoksa istemci boş durumu buna göre seçer. */
    private boolean followingAnyone;
}
