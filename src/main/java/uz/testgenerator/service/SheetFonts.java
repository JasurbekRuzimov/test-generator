package uz.testgenerator.service;

import com.lowagie.text.pdf.BaseFont;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import uz.testgenerator.domain.SheetTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Varaq shablonlari shriftlari (bir marta yuklanadi, barcha hujjatlarda qayta ishlatiladi). */
@Component
public class SheetFonts {

    /** regular: savol matni, medium: modern'da savol, bold: raqamlar, heavy: sarlavha. */
    public record Family(BaseFont regular, BaseFont medium, BaseFont bold, BaseFont italic, BaseFont heavy) {}

    private final Family serif;
    private final Family carlito;
    private final Family inter;

    public SheetFonts() {
        BaseFont serifRegular = load("LiberationSerif-Regular.ttf");
        BaseFont serifBold = load("LiberationSerif-Bold.ttf");
        this.serif = new Family(serifRegular, serifRegular, serifBold, load("LiberationSerif-Italic.ttf"), serifBold);

        BaseFont carlitoRegular = load("Carlito-Regular.ttf");
        BaseFont carlitoBold = load("Carlito-Bold.ttf");
        this.carlito = new Family(carlitoRegular, carlitoRegular, carlitoBold, load("Carlito-Italic.ttf"), carlitoBold);

        BaseFont interRegular = load("Inter-Regular.otf");
        this.inter = new Family(interRegular, load("Inter-Medium.otf"), load("Inter-Bold.otf"), interRegular,
            load("Inter-ExtraBold.otf"));
    }

    public Family forTemplate(SheetTemplate t) {
        return switch (t) {
            case CLASSIC -> serif;
            case COMPACT -> carlito;
            case MODERN, OLYMPIAD -> inter;
        };
    }

    /** Javoblar varaqasi va javoblar kaliti uchun. */
    public Family inter() {
        return inter;
    }

    private static BaseFont load(String file) {
        try (InputStream is = new ClassPathResource("fonts/" + file).getInputStream()) {
            byte[] bytes = is.readAllBytes();
            return BaseFont.createFont(file, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null);
        } catch (IOException e) {
            throw new UncheckedIOException("Shrift yuklanmadi: " + file, e);
        }
    }
}
