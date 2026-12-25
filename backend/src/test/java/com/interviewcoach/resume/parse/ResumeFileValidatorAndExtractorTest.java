package com.interviewcoach.resume.parse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.config.AppProperties;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

class ResumeFileValidatorAndExtractorTest {

    private final ResumeFileValidator validator = new ResumeFileValidator(new AppProperties(
            new AppProperties.Jwt("a-very-strong-test-secret-key-with-at-least-32-bytes", 15, 7),
            new AppProperties.Cookie(false, "Lax", "access_token", "refresh_token", "/api/v1/auth"),
            new AppProperties.Cors("http://localhost:3000"),
            new AppProperties.Auth(true, 16, 32, 1, 16384, 1, 24, 30),
            new AppProperties.Storage("local", "./target/test-uploads", 1024 * 1024, "", "us-east-1", "", "", ""),
            new AppProperties.Mail("mock", "localhost", 1025, "", "", "no-reply@interviewcoach.local"),
            new AppProperties.RateLimit(false, 10, 120, 10),
            new AppProperties.Swagger(false),
            new AppProperties.Ai("mock", "", "", "", 20, 2, 250),
            new AppProperties.Realtime("mock")
    ));
    private final ResumeTextExtractor extractor = new ResumeTextExtractor();

    @Test
    void validatesAndExtractsRealPdfAndDocx() throws Exception {
        byte[] pdf = createPdf("Senior Java Engineer with 5 years experience in Spring Boot and PostgreSQL");
        ResumeFileValidator.ValidatedFile validPdf = validator.validate("../../my-cv.pdf", pdf);
        assertThat(validPdf.sanitizedFilename()).isEqualTo("my-cv.pdf");
        assertThat(validPdf.extension()).isEqualTo("pdf");
        assertThat(validPdf.sha256()).hasSize(64);
        assertThat(extractor.extract(validPdf.bytes(), validPdf.contentType()))
                .contains("Senior Java Engineer", "Spring Boot", "PostgreSQL");

        byte[] docx = createDocx("Built Interview Coach using React, Docker, and Redis.");
        ResumeFileValidator.ValidatedFile validDocx = validator.validate("cv.docx", docx);
        assertThat(validDocx.extension()).isEqualTo("docx");
        assertThat(extractor.extract(validDocx.bytes(), validDocx.contentType()))
                .contains("Interview Coach", "React", "Docker", "Redis");
    }

    @Test
    void rejectsSpoofedBlankOversizedMacroAndZipBombFiles() throws Exception {
        // Spoofed PDF
        assertThatThrownBy(() -> validator.validate("fake.pdf", "not a pdf".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.INVALID_FILE);

        // Wrong / double extensions
        assertThatThrownBy(() -> validator.validate("cv.pdf.exe", "%PDF-1.4".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.INVALID_FILE);
        assertThatThrownBy(() -> validator.validate("cv.docm", new byte[]{'P', 'K', 3, 4}))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.INVALID_FILE);

        // Oversized
        assertThatThrownBy(() -> validator.validate("big.pdf", new byte[1024 * 1024 + 1]))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);

        // Macro inside DOCX
        byte[] macroZip = zipWithEntries(new String[]{"[Content_Types].xml", "word/document.xml", "word/vbaProject.bin"});
        assertThatThrownBy(() -> validator.validate("macro.docx", macroZip))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.INVALID_FILE);

        // Missing word/document.xml
        byte[] plainZip = zipWithEntries(new String[]{"hello.txt"});
        assertThatThrownBy(() -> validator.validate("fake.docx", plainZip))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.INVALID_FILE);

        // Too many zip entries
        String[] many = new String[260];
        for (int i = 0; i < many.length; i++) {
            many[i] = "entry_" + i + ".xml";
        }
        assertThatThrownBy(() -> validator.validate("bomb.docx", zipWithEntries(many)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.INVALID_FILE);

        // Blank image-only PDF rejected during extraction
        byte[] blankPdf = createPdf("");
        assertThatThrownBy(() -> extractor.extract(blankPdf, "application/pdf"))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.INVALID_FILE);
    }

    static byte[] createPdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            if (!text.isEmpty()) {
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    static byte[] createDocx(String text) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText(text);
            doc.write(out);
            return out.toByteArray();
        }
    }

    private static byte[] zipWithEntries(String[] names) throws Exception {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(); ZipOutputStream zos = new ZipOutputStream(out)) {
            for (String name : names) {
                zos.putNextEntry(new ZipEntry(name));
                zos.write("<x/>".getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
            zos.finish();
            return out.toByteArray();
        }
    }
}
