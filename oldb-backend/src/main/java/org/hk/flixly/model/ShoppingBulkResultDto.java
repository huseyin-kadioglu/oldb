package org.hk.flixly.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShoppingBulkResultDto {
    private String operation;
    @Builder.Default
    private List<Long> transferred = new ArrayList<>();
    @Builder.Default
    private List<Long> alreadyInLibrary = new ArrayList<>();
    @Builder.Default
    private List<Long> removedFromShopping = new ArrayList<>();
    @Builder.Default
    private List<Long> skipped = new ArrayList<>();
    private int requested;
    private int succeeded;
}
