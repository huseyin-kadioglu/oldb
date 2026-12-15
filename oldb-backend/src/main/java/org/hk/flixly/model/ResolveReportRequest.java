package org.hk.flixly.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ResolveReportRequest {
    /** REJECT | REMOVE_CONTENT | RESOLVE */
    private String action;
    private String note;
}
