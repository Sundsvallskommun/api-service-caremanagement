package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Who an utbetalning is paid to, each field given in place of the payee's own")
public record LifecarePaymentRecipient(

	@Schema(description = "The name", examples = "Kontoinnehavare A") @Size(max = 255) String name,

	@Schema(description = "The c/o address", examples = "") @Size(max = 255) String careOf,

	@Schema(description = "The street address", examples = "Storgatan 1") @Size(max = 255) String address,

	@Schema(description = "The postal code", examples = "85230") @Size(max = 16) String zipCode,

	@Schema(description = "The postal town", examples = "Sundsvall") @Size(max = 255) String city) {
}
