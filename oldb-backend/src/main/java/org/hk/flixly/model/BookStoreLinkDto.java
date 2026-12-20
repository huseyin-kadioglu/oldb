package org.hk.flixly.model;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookStoreLinkDto {
    private Long id;
    private Long bookId;
    private String storeCode;
    private String storeName;
    private String productUrl;
    private String isbn;
    /** Present only when extracted from a verified Amazon /dp/ URL. */
    private String asin;
    /**
     * Known edition/publisher hint only (e.g. ISBN). Never invented — null when unknown.
     */
    private String secondaryText;
    private boolean active;
    /** Reserved for future affiliate disclosure UI; false until affiliate goes live. */
    private boolean affiliateDisclosure;
    /** Last known customer-visible price from the verified product page. Null when unknown. */
    private java.math.BigDecimal priceAmount;
    private String priceCurrency;
}
