package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hssf.extractor.ExcelExtractor;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.sl.extractor.SlideShowExtractor;
import org.apache.poi.sl.usermodel.SlideShow;
import org.apache.poi.sl.usermodel.SlideShowFactory;
import org.apache.poi.xssf.extractor.XSSFExcelExtractor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Set;

@Slf4j
@Service
public class DocumentParserService {

    private static final Set<String> SUPPORTED_EXT = Set.of(
            "txt", "md", "csv",
            "pdf",
            "doc", "docx",
            "xls", "xlsx",
            "ppt", "pptx"
    );

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;
    /** 单次处理的文本上限，超过需用户分段处理 */
    private static final int MAX_TEXT_LENGTH = 20000;

    public String parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "文件不能为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException(400, "文件大小不能超过 10MB");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new BusinessException(400, "文件名无效");
        }
        String ext = resolveExt(originalName);
        if (!SUPPORTED_EXT.contains(ext)) {
            throw new BusinessException(400, "不支持的文件格式：" + ext + "，支持 txt/md/csv/pdf/doc/docx/xls/xlsx/ppt/pptx");
        }
        try {
            String text = doParse(file.getBytes(), ext);
            if (text == null || text.isBlank()) {
                throw new BusinessException(400, "未能从文件中提取到文本内容，可能是扫描件或空文档");
            }
            // 超长文本不再静默截断，明确提示用户分段处理
            if (text.length() > MAX_TEXT_LENGTH) {
                throw new BusinessException(400, "文本超过 20000 字，请分段处理");
            }
            return text;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("文档解析失败: ext={}, name={}, err={}", ext, originalName, e.getMessage());
            throw new BusinessException(500, "文档解析失败：" + e.getMessage());
        }
    }

    private String doParse(byte[] bytes, String ext) throws Exception {
        switch (ext) {
            case "txt":
            case "md":
            case "csv":
                return new String(bytes, "UTF-8");
            case "pdf":
                return parsePdf(bytes);
            case "doc":
                return parseDoc(bytes);
            case "docx":
                return parseDocx(bytes);
            case "xls":
                return parseXls(bytes);
            case "xlsx":
                return parseXlsx(bytes);
            case "ppt":
            case "pptx":
                return parsePpt(bytes);
            default:
                throw new BusinessException(400, "不支持的文件格式");
        }
    }

    private String parsePdf(byte[] bytes) throws Exception {
        try (PDDocument doc = PDDocument.load(new ByteArrayInputStream(bytes))) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(doc);
        }
    }

    private String parseDoc(byte[] bytes) throws Exception {
        try (HWPFDocument doc = new HWPFDocument(new ByteArrayInputStream(bytes))) {
            WordExtractor extractor = new WordExtractor(doc);
            return extractor.getText();
        }
    }

    private String parseDocx(byte[] bytes) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder sb = new StringBuilder();
            for (XWPFParagraph p : doc.getParagraphs()) {
                String t = p.getText();
                if (t != null && !t.isEmpty()) {
                    sb.append(t).append("\n");
                }
            }
            doc.getTables().forEach(table -> table.getRows().forEach(row -> {
                row.getTableCells().forEach(cell -> {
                    String t = cell.getText();
                    if (t != null && !t.isEmpty()) {
                        sb.append(t).append("\t");
                    }
                });
                sb.append("\n");
            }));
            return sb.toString();
        }
    }

    private String parseXls(byte[] bytes) throws Exception {
        try (HSSFWorkbook wb = new HSSFWorkbook(new ByteArrayInputStream(bytes))) {
            ExcelExtractor extractor = new ExcelExtractor(wb);
            extractor.setIncludeSheetNames(true);
            return extractor.getText();
        }
    }

    private String parseXlsx(byte[] bytes) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            XSSFExcelExtractor extractor = new XSSFExcelExtractor(wb);
            extractor.setIncludeSheetNames(true);
            return extractor.getText();
        }
    }

    private String parsePpt(byte[] bytes) throws Exception {
        try (InputStream is = new ByteArrayInputStream(bytes);
             SlideShow<?, ?> ss = SlideShowFactory.create(is)) {
            SlideShowExtractor<?, ?> extractor = new SlideShowExtractor<>(ss);
            return extractor.getText();
        }
    }

    private String resolveExt(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot >= filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase();
    }
}
