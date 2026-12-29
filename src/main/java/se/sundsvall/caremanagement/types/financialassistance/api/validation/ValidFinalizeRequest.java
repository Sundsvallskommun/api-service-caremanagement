package se.sundsvall.caremanagement.types.financialassistance.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import se.sundsvall.caremanagement.types.financialassistance.api.validation.impl.ValidFinalizeRequestConstraintValidator;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Documented
@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = ValidFinalizeRequestConstraintValidator.class)
public @interface ValidFinalizeRequest {

	String message() default "invalid finalize request";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
