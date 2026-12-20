package org.hk.flixly.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class ShoppingBulkRequest {
    /** TRANSFER_TO_LIBRARY | REMOVE_FROM_SHOPPING */
    private String operation;
    private List<Long> bookIds = new ArrayList<>();
}
