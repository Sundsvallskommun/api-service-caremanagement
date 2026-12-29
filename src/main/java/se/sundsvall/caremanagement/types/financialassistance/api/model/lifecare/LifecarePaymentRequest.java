package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * The utbetalning form's values, registered in Lifecare by lifecare-integrator. The payee is named by its id among the
 * options; Lifecare takes its account and address from it.
 */
@Schema(description = "An utbetalning to register on the errand's insats in Lifecare")
public record LifecarePaymentRequest(

	@Schema(description = "Utbetalningsdatum, yyyy-MM-dd; Lifecare's proposed date when left out", examples = "2026-09-21") @Pattern(regexp = DATE, message = "must be a date as yyyy-MM-dd") String paymentDate,

	@Schema(description = "The amount; must be above 0", examples = "3000", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Positive BigDecimal amount,

	@Schema(description = "The month the utbetalning concerns, yyyy-MM", examples = "2026-09", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Pattern(regexp = MONTH, message = "must be a month as yyyy-MM") String applicationMonth,

	@Schema(description = "The code of a betalsätt among the options", examples = "14", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Integer paymentMethodCode,

	@Schema(description = "The id of a payee among the options, with the same betalsätt; 2147483646 pays to the recipient's address", examples = "2", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Integer payeeId,

	@Schema(description = "Kontering: the ändamål (Lifecare purpose) of a konteringsrad among the options; needed when the insats has more than one", examples = "1") Integer purpose,

	@Schema(description = "Who the utbetalning is paid to, each field given in place of the payee's own; its name is needed with payee 2147483646") @Valid LifecarePaymentRecipient recipient,

	@Schema(description = "Lokalbetalningsnummer", examples = "4711") @Size(max = 64) String localPaymentNumber,

	@Schema(description = "Invoice number", examples = "123") @Size(max = 64) String invoiceNumber,

	@ArraySchema(arraySchema = @Schema(description = "Message rows, at most seven"), schema = @Schema(maxLength = 255)) @Size(max = 7) List<@Size(max = 255) String> messageLines) {

	static final String DATE = "^\\d{4}-\\d{2}-\\d{2}$";
	static final String MONTH = "^\\d{4}-(0[1-9]|1[0-2])$";
}
