package dev.prumo.analysis;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import dev.prumo.manifest.Ecosystem;

/** Registro de uma análise feita (sem o conteúdo do manifesto, que pode ser privado). */
@Entity
@Table(name = "analysis")
public class Analysis {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Ecosystem ecosystem;

    @Column(name = "dependency_count", nullable = false)
    private int dependencyCount;

    private Integer score;

    @Column(length = 1)
    private String grade;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Analysis() {
    }

    public Analysis(UUID id, Ecosystem ecosystem, int dependencyCount, Integer score, String grade,
                    Instant createdAt) {
        this.id = id;
        this.ecosystem = ecosystem;
        this.dependencyCount = dependencyCount;
        this.score = score;
        this.grade = grade;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public Ecosystem getEcosystem() {
        return ecosystem;
    }

    public int getDependencyCount() {
        return dependencyCount;
    }

    public Integer getScore() {
        return score;
    }

    public String getGrade() {
        return grade;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
