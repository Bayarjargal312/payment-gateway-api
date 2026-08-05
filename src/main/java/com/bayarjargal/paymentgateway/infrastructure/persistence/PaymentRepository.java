package com.bayarjargal.paymentgateway.infrastructure.persistence;

import com.bayarjargal.paymentgateway.domain.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Page<Payment> findByMerchantId(String merchantId, Pageable pageable);
}
