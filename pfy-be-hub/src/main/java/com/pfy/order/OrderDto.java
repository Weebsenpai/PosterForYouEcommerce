package com.pfy.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.pfy.user.AddressDto;

/** Matches the Angular `Order` interface. Item prices are the snapshot taken at purchase time. */
public record OrderDto(
        String id,
        String buyerId,
        String buyerName,
        List<Item> items,
        AddressDto shippingAddress,
        String status,
        BigDecimal subtotal,
        BigDecimal shipping,
        BigDecimal total,
        BigDecimal discount,
        String couponCode,
        String paymentMethod,
        Instant createdAt,
        Instant updatedAt,
        String trackingNumber) {

    public record Item(String id, ItemProduct product, int quantity, String size) {}

    public record ItemProduct(String id, String title, BigDecimal price, List<String> images, String sellerId) {}

    public OrderDto withItems(List<Item> newItems) {
        return new OrderDto(id, buyerId, buyerName, newItems, shippingAddress, status, subtotal, shipping, total,
                discount, couponCode, paymentMethod, createdAt, updatedAt, trackingNumber);
    }
}
