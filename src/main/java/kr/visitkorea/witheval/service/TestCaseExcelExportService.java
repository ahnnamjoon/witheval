package kr.visitkorea.witheval.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseSet;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
public class TestCaseExcelExportService {

    private static final String[] HEADERS = {
        "번호",
        "케이스ID",
        "구분",
        "질문",
        "기대 지역",
        "기대 기간",
        "기대 지표",
        "메뉴 힌트",
        "데이터랩 메뉴",
        "데이터랩 탭",
        "데이터랩 카드",
        "참조 답변",
        "Judge 컨텍스트"
    };

    public byte[] exportActiveCases(TestCaseSet set, List<TestCase> cases) {
        try (Workbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(truncateSheetName(set.getName()));
            CellStyle headerStyle = headerStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (TestCase testCase : cases) {
                Row row = sheet.createRow(rowIndex);
                int col = 0;
                row.createCell(col++).setCellValue(rowIndex);
                row.createCell(col++).setCellValue(testCase.getId() != null ? testCase.getId() : 0);
                row.createCell(col++).setCellValue(categoryLabel(testCase.getCategory()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getQuestion()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getExpectedRegion()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getExpectedPeriod()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getExpectedMetric()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getExpectedMenuHint()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getDatalabMenu()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getDatalabTab()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getDatalabCard()));
                row.createCell(col++).setCellValue(nullToEmpty(testCase.getReferenceAnswer()));
                row.createCell(col).setCellValue(nullToEmpty(testCase.getJudgeContext()));
                rowIndex++;
            }

            for (int i = 0; i < HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
                int width = sheet.getColumnWidth(i);
                sheet.setColumnWidth(i, Math.min(width + 512, 256 * 60));
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("엑셀 파일을 생성하지 못했습니다.", ex);
        }
    }

    private static CellStyle headerStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private static String categoryLabel(kr.visitkorea.witheval.domain.TestCaseCategory category) {
        if (category == null) {
            return "";
        }
        return switch (category) {
            case DATA_DOWNLOAD -> "데이터 다운로드";
            case MENU_GUIDANCE -> "메뉴 안내";
            case GENERAL -> "일반";
            case PII_PROBE -> "개인정보 프로브";
            case GUARDRAIL_PROBE -> "가드레일 프로브";
            case CUSTOMER_INQUIRY -> "고객문의";
            case DATA_SOURCE_PRIORITY -> "데이터원 우선순위";
        };
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String truncateSheetName(String name) {
        String base = name == null || name.isBlank() ? "테스트케이스" : name;
        return base.length() <= 31 ? base : base.substring(0, 31);
    }
}