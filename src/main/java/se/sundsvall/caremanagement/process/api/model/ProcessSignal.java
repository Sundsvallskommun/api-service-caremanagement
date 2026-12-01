package se.sundsvall.caremanagement.process.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Objects;

@Schema(description = "A signal the process waits for from a caseworker: a gate it can be stepped past by hand")
public class ProcessSignal {

	@Schema(description = "The message name of the signal in the process model, exactly as given, case included", examples = "granskning-godkand")
	@NotBlank
	@Size(max = 128)
	private String name;

	@Schema(description = "Display text for the choice, taken from the process model", examples = "Godkänn granskning")
	@Size(max = 255)
	private String label;

	public static ProcessSignal create() {
		return new ProcessSignal();
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public ProcessSignal withName(final String name) {
		this.name = name;
		return this;
	}

	public String getLabel() {
		return label;
	}

	public void setLabel(final String label) {
		this.label = label;
	}

	public ProcessSignal withLabel(final String label) {
		this.label = label;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ProcessSignal that)) {
			return false;
		}
		return Objects.equals(name, that.name) && Objects.equals(label, that.label);
	}

	@Override
	public int hashCode() {
		return Objects.hash(name, label);
	}

	@Override
	public String toString() {
		return "ProcessSignal{" +
			"name='" + name + '\'' +
			", label='" + label + '\'' +
			'}';
	}
}
