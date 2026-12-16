package dev.prumo.analysis;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalysisRepository extends JpaRepository<Analysis, UUID> {
}
