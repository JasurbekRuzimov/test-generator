package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import uz.testgenerator.domain.SheetSettingsEntity;

public interface SheetSettingsRepository extends JpaRepository<SheetSettingsEntity, Long> {
}
