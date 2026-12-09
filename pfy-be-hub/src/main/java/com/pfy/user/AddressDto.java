package com.pfy.user;

import jakarta.validation.constraints.Size;

public record AddressDto(
        @Size(max = 200) String street,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 20) String zip,
        @Size(max = 100) String country) {

    public boolean isComplete() {
        return notBlank(street) && notBlank(city) && notBlank(state) && notBlank(zip) && notBlank(country);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
