package com.sohosuite.backend.dto;

import com.sohosuite.backend.entity.BusinessTaxRegistration;
import com.sohosuite.backend.enums.TaxRegistrationStatus;

public record BusinessTaxRegistrationResponse(Long id, String registrationType,
        String registrationNumber, String jurisdiction, TaxRegistrationStatus status) {
    public static BusinessTaxRegistrationResponse from(BusinessTaxRegistration row) {
        return new BusinessTaxRegistrationResponse(row.getId(), row.getRegistrationType(),
                row.getRegistrationNumber(), row.getJurisdiction(), row.getStatus());
    }
}
