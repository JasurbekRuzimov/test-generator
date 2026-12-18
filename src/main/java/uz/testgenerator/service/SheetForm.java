package uz.testgenerator.service;

import uz.testgenerator.domain.SheetSettingsEntity;
import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.domain.SheetTemplate.OptionLayout;

/**
 * Generate sahifasidagi "Varaq shabloni" va "Varaq sozlamalari" maydonlari.
 * Checkbox'lar Spring'ning "_nom" belgisi bilan yuboriladi: belgilanmasa false bo'ladi.
 */
public class SheetForm {

    private SheetTemplate template = SheetTemplate.CLASSIC;
    private String schoolName;
    private String sheetTitle;
    private String className;
    private String teacher;
    private String duration;
    private int fontSize = 12;
    private int columns = 1;
    private OptionLayout optionLayout = OptionLayout.INLINE;
    private boolean studentFields;
    private boolean answerSheet;
    private boolean keyInVariant;
    private String accentColor;
    private boolean remember;

    public static SheetForm from(SheetSettingsEntity s) {
        SheetForm f = new SheetForm();
        f.template = s.getTemplate();
        f.schoolName = s.getSchoolName();
        f.sheetTitle = s.getSheetTitle();
        f.className = s.getClassName();
        f.teacher = s.getTeacher();
        f.duration = s.getDuration();
        f.fontSize = s.getFontSize();
        f.columns = s.getColumns();
        f.optionLayout = s.getOptionLayout();
        f.studentFields = s.isStudentFields();
        f.answerSheet = s.isAnswerSheet();
        f.keyInVariant = s.isKeyInVariant();
        f.accentColor = s.getAccentColor() == null ? SheetOptions.ACCENT_COLORS.get(0) : s.getAccentColor();
        f.remember = true;
        return f;
    }

    public SheetTemplate getTemplate() { return template; }
    public void setTemplate(SheetTemplate template) { this.template = template; }
    public String getSchoolName() { return schoolName; }
    public void setSchoolName(String schoolName) { this.schoolName = schoolName; }
    public String getSheetTitle() { return sheetTitle; }
    public void setSheetTitle(String sheetTitle) { this.sheetTitle = sheetTitle; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public String getTeacher() { return teacher; }
    public void setTeacher(String teacher) { this.teacher = teacher; }
    public String getDuration() { return duration; }
    public void setDuration(String duration) { this.duration = duration; }
    public int getFontSize() { return fontSize; }
    public void setFontSize(int fontSize) { this.fontSize = fontSize; }
    public int getColumns() { return columns; }
    public void setColumns(int columns) { this.columns = columns; }
    public OptionLayout getOptionLayout() { return optionLayout; }
    public void setOptionLayout(OptionLayout optionLayout) { this.optionLayout = optionLayout; }
    public boolean isStudentFields() { return studentFields; }
    public void setStudentFields(boolean studentFields) { this.studentFields = studentFields; }
    public boolean isAnswerSheet() { return answerSheet; }
    public void setAnswerSheet(boolean answerSheet) { this.answerSheet = answerSheet; }
    public boolean isKeyInVariant() { return keyInVariant; }
    public void setKeyInVariant(boolean keyInVariant) { this.keyInVariant = keyInVariant; }
    public String getAccentColor() { return accentColor; }
    public void setAccentColor(String accentColor) { this.accentColor = accentColor; }
    public boolean isRemember() { return remember; }
    public void setRemember(boolean remember) { this.remember = remember; }
}
