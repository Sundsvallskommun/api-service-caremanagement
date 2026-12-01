package se.sundsvall.caremanagement.process.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.Objects;

@Schema(description = "Why a process failed or is retrying, as the process describes it")
public class ProcessError {

	@Schema(description = "Error code as reported by the process. Not interpreted by this service", examples = "INCIDENT")
	@Size(max = 64)
	private String code;

	@Schema(description = "Human readable explanation of the failure. Must not carry personal data", examples = "Timeout against Lifecare after 30 s")
	@Size(max = 2048)
	private String message;

	public static ProcessError create() {
		return new ProcessError();
	}

	public String getCode() {
		return code;
	}

	public void setCode(final String code) {
		this.code = code;
	}

	public ProcessError withCode(final String code) {
		this.code = code;
		return this;
	}

	public String getMessage() {
		return message;
	}

	public void setMessage(final String message) {
		this.message = message;
	}

	public ProcessError withMessage(final String message) {
		this.message = message;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ProcessError that)) {
			return false;
		}
		return Objects.equals(code, that.code) && Objects.equals(message, that.message);
	}

	@Override
	public int hashCode() {
		return Objects.hash(code, message);
	}

	@Override
	public String toString() {
		return "ProcessError{" +
			"code='" + code + '\'' +
			", message='" + message + '\'' +
			'}';
	}
}
