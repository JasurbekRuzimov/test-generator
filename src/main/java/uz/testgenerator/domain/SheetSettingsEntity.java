package uz.testgenerator.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** O'qituvchining eslab qolingan varaq sozlamalari (har foydalanuvchiga bitta qator). */
@Entity
@Table(name = "sheet_settings")
public class SheetSettingsEntity {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SheetTemplate template = SheetTemplate.CLASSIC;

    @Column(length = 200)
    private String schoolName;

    @Column(length = 200)
    private String sheetTitle;

    @Column(length = 100)
    private String className;

    @Column(length = 100)
    private String teacher;

    @Column(length = 50)
    private String duration;

    @Column(nullable = false)
    private int fontSize = 12;

    @Column(name = "columns_count", nullable = false)
    private int columns = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SheetTemplate.OptionLayout optionLayout = SheetTemplate.OptionLayout.INLINE;

    @Column(nullable = false)
    private boolean studentFields = true;

    @Column(nullable = false)
    private boolean answerSheet;

    @Column(nullable = false)
    private boolean keyInVariant;

    @Column(length = 7)
    private String accentColor;

    @Column(columnDefinition = "bytea")
    private byte[] logo;

    @Column(length = 50)
    private String logoContentType;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected SheetSettingsEntity() {}

    public SheetSettingsEntity(Long userId) {
        this.userId = userId;
    }

    public Long getUserId() { return userId; }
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
    public SheetTemplate.OptionLayout getOptionLayout() { return optionLayout; }
    public void setOptionLayout(SheetTemplate.OptionLayout optionLayout) { this.optionLayout = optionLayout; }
    public boolean isStudentFields() { return studentFields; }
    public void setStudentFields(boolean studentFields) { this.studentFields = studentFields; }
    public boolean isAnswerSheet() { return answerSheet; }
    public void setAnswerSheet(boolean answerSheet) { this.answerSheet = answerSheet; }
    public boolean isKeyInVariant() { return keyInVariant; }
    public void setKeyInVariant(boolean keyInVariant) { this.keyInVariant = keyInVariant; }
    public String getAccentColor() { return accentColor; }
    public void setAccentColor(String accentColor) { this.accentColor = accentColor; }
    public byte[] getLogo() { return logo; }
    public String getLogoContentType() { return logoContentType; }
    public void setLogo(byte[] logo, String contentType) {
        this.logo = logo;
        this.logoContentType = contentType;
    }
    public boolean hasLogo() { return logo != null && logo.length > 0; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void touch() { this.updatedAt = Instant.now(); }
}
