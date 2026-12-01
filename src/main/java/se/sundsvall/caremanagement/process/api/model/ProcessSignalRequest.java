package se.sundsvall.caremanagement.process.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Objects;

@Schema(description = "A request to step a process past a gate it waits at")
public class ProcessSignalRequest {

	@Schema(description = "The name of the signal to send. Has to be one of awaitingSignals on the process right now, exactly as given there",
		examples = "granskning-godkand")
	@NotBlank
	@Size(max = 128)
	private String signal;

	public static ProcessSignalRequest create() {
		return new ProcessSignalRequest();
	}

	public String getSignal() {
		return signal;
	}

	public void setSignal(final String signal) {
		this.signal = signal;
	}

	public ProcessSignalRequest withSignal(final String signal) {
		this.signal = signal;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ProcessSignalRequest that)) {
			return false;
		}
		return Objects.equals(signal, that.signal);
	}

	@Override
	public int hashCode() {
		return Objects.hash(signal);
	}

	@Override
	public String toString() {
		return "ProcessSignalRequest{" +
			"signal='" + signal + '\'' +
			'}';
	}
}
