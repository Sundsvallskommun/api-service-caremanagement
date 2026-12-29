package se.sundsvall.caremanagement.attachments.service;

import fr.opensagres.poi.xwpf.converter.pdf.PdfConverter;
import fr.opensagres.poi.xwpf.converter.pdf.PdfOptions;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.sundsvall.caremanagement.shared.SourceFile;
import se.sundsvall.dept44.problem.Problem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

final class PdfCombiner {

	private static final Logger LOG = LoggerFactory.getLogger(PdfCombiner.class);

	private static final String DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
	private static final String DOC_MIME = "application/msword";
	private static final byte[] PDF_MAGIC = {
		'%', 'P', 'D', 'F'
	};
	private static final float MARGIN = 50f;
	private static final float FONT_SIZE = 12f;
	private static final float LEADING = 16f;
	private static final int WRAP = 90;

	/** Every source is held in memory as bytes and again as a PDDocument, so the total is capped. */
	private static final long MAX_TOTAL_INPUT_BYTES = 50L * 1024 * 1024;

	private PdfCombiner() {}

	static byte[] combine(final List<SourceFile> sources) {
		final var totalBytes = sources.stream()
			.map(SourceFile::content)
			.filter(Objects::nonNull)
			.mapToLong(content -> content.length)
			.sum();
		if (totalBytes > MAX_TOTAL_INPUT_BYTES) {
			throw Problem.valueOf(PAYLOAD_TOO_LARGE, "Attachments are too large to combine into a single PDF (%d bytes, max %d).".formatted(totalBytes, MAX_TOTAL_INPUT_BYTES));
		}

		// PDFBox's appendDocument keeps lazy references into the sources, so close them only after saving.
		final var documents = new ArrayList<PDDocument>();
		try (final var result = new PDDocument()) {
			final var merger = new PDFMergerUtility();
			for (final var source : sources) {
				final var document = toDocument(source);
				documents.add(document);
				merger.appendDocument(result, document);
			}

			final var output = new ByteArrayOutputStream();
			result.save(output);
			return output.toByteArray();
		} catch (final IOException e) {
			throw Problem.valueOf(INTERNAL_SERVER_ERROR, "Could not combine attachments into a PDF: %s".formatted(e.getMessage()));
		} finally {
			documents.forEach(IOUtils::closeQuietly);
		}
	}

	/** Never throws: a file that cannot be rendered becomes a placeholder page. */
	private static PDDocument toDocument(final SourceFile source) {
		final var name = ofNullable(source.fileName()).orElse("bilaga");
		try {
			if (isPdf(source)) {
				return Loader.loadPDF(source.content());
			}
			if (isImage(source)) {
				return imageDocument(source.content(), name);
			}
			if (isDocx(source)) {
				return Loader.loadPDF(docxToPdf(source.content()));
			}
			if (isDoc(source)) {
				return docToDocument(source.content());
			}
			LOG.info("Attachment '{}' (type '{}') has no inline renderer — using a placeholder page in the combined PDF", sanitizeForLogging(name), sanitizeForLogging(source.contentType()));
			return textDocument("Bilaga: %s (filtypen kunde inte infogas i sammanställningen)".formatted(name));
		} catch (final Exception e) {
			// Log the exception class only; the file content is never logged.
			LOG.warn("Attachment '{}' could not be rendered into the combined PDF ({}) — using a placeholder page", sanitizeForLogging(name), e.getClass().getSimpleName());
			return textDocument("Bilaga: %s (kunde inte läsas: %s)".formatted(name, e.getMessage()));
		}
	}

	private static boolean isPdf(final SourceFile source) {
		return startsWith(source.content(), PDF_MAGIC)
			|| "application/pdf".equalsIgnoreCase(source.contentType())
			|| hasExtension(source.fileName(), ".pdf");
	}

	private static boolean isImage(final SourceFile source) {
		return ofNullable(source.contentType()).filter(type -> type.toLowerCase().startsWith("image/")).isPresent()
			|| hasExtension(source.fileName(), ".png", ".jpg", ".jpeg", ".gif", ".bmp", ".tif", ".tiff");
	}

	private static boolean isDocx(final SourceFile source) {
		return DOCX_MIME.equalsIgnoreCase(source.contentType())
			|| hasExtension(source.fileName(), ".docx");
	}

	private static boolean isDoc(final SourceFile source) {
		return DOC_MIME.equalsIgnoreCase(source.contentType())
			|| hasExtension(source.fileName(), ".doc");
	}

	private static PDDocument imageDocument(final byte[] content, final String name) throws IOException {
		final var document = new PDDocument();
		final var image = PDImageXObject.createFromByteArray(document, content, name);

		final PDRectangle pageSize;
		if (image.getWidth() > image.getHeight()) {
			pageSize = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
		} else {
			pageSize = PDRectangle.A4;
		}
		final var page = new PDPage(pageSize);
		document.addPage(page);

		final var scale = Math.min(Math.min((pageSize.getWidth() - 2 * MARGIN) / image.getWidth(), (pageSize.getHeight() - 2 * MARGIN) / image.getHeight()), 1f);
		final var width = image.getWidth() * scale;
		final var height = image.getHeight() * scale;
		final var x = (pageSize.getWidth() - width) / 2;
		final var y = (pageSize.getHeight() - height) / 2;

		try (final var contentStream = new PDPageContentStream(document, page)) {
			contentStream.drawImage(image, x, y, width, height);
		}
		return document;
	}

	private static byte[] docxToPdf(final byte[] content) throws IOException {
		try (final var input = new ByteArrayInputStream(content);
			final var document = new XWPFDocument(input);
			final var output = new ByteArrayOutputStream()) {
			PdfConverter.getInstance().convert(document, output, PdfOptions.getDefault());
			return output.toByteArray();
		}
	}

	/** Legacy .doc has no in-process renderer, so lay out its extracted text. */
	private static PDDocument docToDocument(final byte[] content) throws IOException {
		try (final var input = new ByteArrayInputStream(content);
			final var document = new HWPFDocument(input);
			final var extractor = new WordExtractor(document)) {
			return textDocument(extractor.getText());
		}
	}

	static PDDocument textDocument(final String text) {
		try {
			final var lines = layout(text);
			final var document = new PDDocument();
			var index = 0;
			do {
				final var page = new PDPage(PDRectangle.A4);
				document.addPage(page);
				try (final var contentStream = new PDPageContentStream(document, page)) {
					contentStream.beginText();
					contentStream.setFont(new PDType1Font(FontName.HELVETICA), FONT_SIZE);
					contentStream.setLeading(LEADING);
					contentStream.newLineAtOffset(MARGIN, PDRectangle.A4.getHeight() - MARGIN);
					var y = PDRectangle.A4.getHeight() - MARGIN;
					while (index < lines.size() && y > MARGIN) {
						contentStream.showText(lines.get(index));
						contentStream.newLine();
						y -= LEADING;
						index++;
					}
					contentStream.endText();
				}
			} while (index < lines.size());
			return document;
		} catch (final IOException e) {
			throw Problem.valueOf(INTERNAL_SERVER_ERROR, "Could not render text page: %s".formatted(e.getMessage()));
		}
	}

	private static List<String> layout(final String text) {
		final var lines = new ArrayList<String>();
		for (final var raw : text.split("\r\n|\r|\n", -1)) {
			final var clean = sanitize(raw);
			if (clean.isEmpty()) {
				lines.add("");
				continue;
			}
			for (var start = 0; start < clean.length(); start += WRAP) {
				lines.add(clean.substring(start, Math.min(start + WRAP, clean.length())));
			}
		}
		if (lines.isEmpty()) {
			return List.of("");
		}
		return lines;
	}

	/** The standard Helvetica font cannot render characters above Latin-1. */
	private static String sanitize(final String text) {
		final var builder = new StringBuilder(text.length());
		for (final var character : text.toCharArray()) {
			if (character == '\t') {
				builder.append("    ");
			} else if (character < 32) {
				builder.append(' ');
			} else if (character <= 255) {
				builder.append(character);
			} else {
				builder.append('?');
			}
		}
		return builder.toString();
	}

	private static boolean startsWith(final byte[] content, final byte[] prefix) {
		if (content == null || content.length < prefix.length) {
			return false;
		}
		for (var i = 0; i < prefix.length; i++) {
			if (content[i] != prefix[i]) {
				return false;
			}
		}
		return true;
	}

	private static boolean hasExtension(final String fileName, final String... extensions) {
		final var lower = ofNullable(fileName).map(String::toLowerCase).orElse("");
		return Arrays.stream(extensions).anyMatch(lower::endsWith);
	}
}
