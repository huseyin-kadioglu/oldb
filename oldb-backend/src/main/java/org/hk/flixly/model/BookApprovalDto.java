package org.hk.flixly.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BookApprovalDto {

    private Long id;
    private String title;
    private String originalTitle;

    private Long authorId;
    private Long publisherId;
    private Long translatorId;
    private Integer pageCount;

    private String coverUrl;
    private String description;
    private int year;
    private boolean isWonNobelPrize;

    @JsonProperty("isEditorChoice")
    private boolean editorChoice;
    @JsonProperty("isWeeklyPick")
    private boolean weeklyPick;
    @JsonProperty("isNewRelease")
    private boolean newRelease;
    private String adminNotes;
    private String editorNotes;

    private String genres;
    private String language;
    /** Original work language — distinct from catalog/listing language. */
    private String originalLanguage;
    private String isbn;

    /** Haftanın kitabı başka kaydı ezecekse FE true gönderir */
    private boolean confirmWeeklyPickReplace;
}
