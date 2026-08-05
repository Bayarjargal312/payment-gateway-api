package com.bayarjargal.paymentgateway.api;

import com.bayarjargal.paymentgateway.api.dto.WebhookConfigRequest;
import com.bayarjargal.paymentgateway.api.dto.WebhookConfigResponse;
import com.bayarjargal.paymentgateway.domain.MerchantWebhookConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Merchant webhook configuration endpoints.
 */
@RestController
@Validated
@RequestMapping("/api/v1/merchants/{merchantId}/webhook-config")
@Tag(name = "Merchant Webhooks", description = "Per-merchant webhook destination configuration")
public class MerchantWebhookController {

    private final MerchantWebhookConfigService configService;

    public MerchantWebhookController(MerchantWebhookConfigService configService) {
        this.configService = configService;
    }

    @PutMapping
    @Operation(summary = "Create or replace the merchant's webhook configuration")
    public WebhookConfigResponse upsert(
            @PathVariable
            @NotBlank
            @Size(max = 64)
            @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "merchantId may only contain letters, digits, '-' and '_'")
            String merchantId,
            @Valid @RequestBody WebhookConfigRequest request) {
        return WebhookConfigResponse.from(configService.upsert(
                merchantId, request.endpointUrl(), request.secret(), request.enabledOrDefault()));
    }

    @GetMapping
    @Operation(summary = "Get the merchant's webhook configuration")
    public WebhookConfigResponse get(@PathVariable String merchantId) {
        return WebhookConfigResponse.from(configService.get(merchantId));
    }
}
