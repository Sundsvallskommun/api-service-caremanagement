package se.sundsvall.caremanagement.types.financialassistance.service.mapper;

import java.util.List;
import java.util.stream.Stream;

// The whole of what a caller gets from SSBTEK: the fields Draken's payment view reads, and no identity fields. Add a
// path only for a screen that shows it, never a wildcard.
public final class SsbtekPaymentViewFields {

	private static final List<String> PERIOD = List.of("fran", "till", "from", "tom");

	private static final String NETTOBELOPP = "nettobelopp";
	private static final String BRUTTOBELOPP = "bruttobelopp";

	private static final List<String> FK_DETAIL = concat(
		under("period", PERIOD),
		described("forman"),
		described("beloppstyp"),
		List.of("omfattning.taljare", "omfattning.namnare", "timmar", "dagar"),
		amount(NETTOBELOPP),
		amount(BRUTTOBELOPP),
		amount("avdragsbelopp"),
		amount("skattebelopp"));

	private static final List<String> FK_PAYMENT = concat(
		List.of("datum"),
		described("typ"),
		described("formansfamilj"),
		under("period", PERIOD),
		amount(NETTOBELOPP),
		amount(BRUTTOBELOPP),
		amount("avdragsbelopp"),
		amount("skattebelopp"),
		under("utbetalningsdetalj", FK_DETAIL));

	private static final List<String> PM_PAYMENT = concat(
		List.of("utbetalningsdatum", NETTOBELOPP, BRUTTOBELOPP),
		under("utbetalningsperiod", PERIOD),
		under("avdrag", concat(List.of("belopp", "avdragstyp.kod"), described("avdragstyp"))),
		under("utbetalningsrader", concat(
			List.of("belopp", "formansgrupp.kod"),
			described("formansgrupp"),
			described("utbetalningsforman"),
			described("beloppstyp"))));

	private static final List<String> SO_PAYMENT = List.of("Utbetalningsdatum", "NettoEfterAvdrag", "NettoEfterSkatt", "AvserFrom", "AvserTom");

	// SSBTEK puts Pensionsmyndigheten's payments at the top of Försäkringskassan's answer (fk), and the unemployment funds'
	// under so.
	static final List<String> PATHS = concat(
		under("fk.formansinformation.utbetalningsuppgift", FK_PAYMENT),
		under("fk.formansinformation.preliminarautbetalningar", FK_PAYMENT),
		under("fk.utbetalningar", PM_PAYMENT),
		under("fk.preliminaraUtbetalningar", PM_PAYMENT),
		under("so.ArbetsloshetsersattningLista.Arbetsloshetsersattning.Utbetalningar", SO_PAYMENT));

	public static final SsbtekFieldAllowlist ALLOWLIST = SsbtekFieldAllowlist.of(PATHS);

	private SsbtekPaymentViewFields() {}

	// Draken reads a code node as its beskrivning, else its namn, else the node itself as text.
	private static List<String> described(final String node) {
		return List.of(node, node + ".beskrivning", node + ".namn");
	}

	// Draken reads an amount as its summa, else the node itself as a number.
	private static List<String> amount(final String node) {
		return List.of(node, node + ".summa");
	}

	private static List<String> under(final String prefix, final List<String> fields) {
		return fields.stream().map(field -> prefix + "." + field).toList();
	}

	@SafeVarargs
	private static List<String> concat(final List<String>... groups) {
		return Stream.of(groups).flatMap(List::stream).toList();
	}
}
