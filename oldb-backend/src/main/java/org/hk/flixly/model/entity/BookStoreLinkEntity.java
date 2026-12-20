package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "book_store_links")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookStoreLinkEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "book_id", nullable = false)
    private Long bookId;

    @Column(name = "store_code", nullable = false, length = 32)
    private String storeCode;

    @Column(name = "product_url", nullable = false, length = 1000)
    private String productUrl;

    @Column(length = 32)
    private String isbn;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "price_amount", precision = 10, scale = 2)
    private BigDecimal priceAmount;

    @Column(name = "price_currency", length = 8)
    private String priceCurrency;

    @Column(name = "price_fetched_at")
    private LocalDateTime priceFetchedAt;

    @Column(name = "created_by", length = 64)
    private String createdBy;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
