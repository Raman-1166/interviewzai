package com.interviewcoach.resume.parse;

import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

@Component
public class ResumeTextExtractor {

    private static final int MAX_PDF_PAGES = 20;
    private static final int MAX_EXTRACTED_CHARS = 100_000;

    static {
        ZipSecureFile.setMinInflateRatio(0.01);
        ZipSecureFile.setMaxEntrySize(10L * 1024L * 1024L);
    }

    public String extract(byte[] bytes, String contentType) {
        String text = "application/pdf".equals(contentType)
                ? extractPdf(bytes)
                : extractDocx(bytes);
        String cleaned = text == null ? "" : text.replace("\u0000", "").trim();
        if (cleaned.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_FILE,
                    "No selectable text was found in this resume. Upload a text-based PDF/DOCX or enter skills manually.");
        }
        return cleaned.length() > MAX_EXTRACTED_CHARS ? cleaned.substring(0, MAX_EXTRACTED_CHARS) : cleaned;
    }

    private static String extractPdf(byte[] bytes) {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted()) {
                throw new ApiException(ErrorCode.INVALID_FILE, "Password-protected PDFs are not supported.");
            }
            int pages = document.getNumberOfPages();
            if (pages > MAX_PDF_PAGES) {
                throw new ApiException(ErrorCode.INVALID_FILE, "Resume PDF exceeds the maximum of " + MAX_PDF_PAGES + " pages.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(pages);
            return stripper.getText(document);
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INVALID_FILE, "Could not extract text from PDF.");
        }
    }

    private static String extractDocx(byte[] bytes) {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder sb = new StringBuilder();
            for (XWPFParagraph paragraph : doc.getParagraphs()) {
                String pText = paragraph.getText();
                if (pText != null && !pText.isBlank()) {
                    sb.append(pText.trim()).append('\n');
                }
                if (sb.length() >= MAX_EXTRACTED_CHARS) {
                    return sb.toString();
                }
            }
            for (XWPFTable table : doc.getTables()) {
                for (XWPFTableRow row : table.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        String cText = cell.getText();
                        if (cText != null && !cText.isBlank()) {
                            sb.append(cText.trim()).append('\n');
                        }
                    }
                    if (sb.length() >= MAX_EXTRACTED_CHARS) {
                        return sb.toString();
                    }
                }
            }
            return sb.toString();
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INVALID_FILE, "Could not extract text from DOCX.");
        }
    }
}
