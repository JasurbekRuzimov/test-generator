package uz.testgenerator.web;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import uz.testgenerator.service.TemplateFileService;

/** Import shablonlarini yuklab berish (ochiq: landing sahifadan ham havola qilish mumkin). */
@Controller
public class TemplateFileController {

    private final TemplateFileService templates;

    public TemplateFileController(TemplateFileService templates) {
        this.templates = templates;
    }

    @GetMapping("/files/shablon.docx")
    @ResponseBody
    public ResponseEntity<byte[]> docx() {
        return file(templates.docx(), "examaker-shablon.docx",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    }

    @GetMapping("/files/shablon.xlsx")
    @ResponseBody
    public ResponseEntity<byte[]> xlsx() {
        return file(templates.xlsx(), "examaker-shablon.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }

    private static ResponseEntity<byte[]> file(byte[] body, String name, String type) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
            .contentType(MediaType.parseMediaType(type))
            .body(body);
    }
}
