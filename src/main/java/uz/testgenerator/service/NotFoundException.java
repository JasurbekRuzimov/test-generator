package uz.testgenerator.service;

/** Topilmadi yoki boshqa foydalanuvchiga tegishli: ikkala holatda ham 404 qaytadi. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
