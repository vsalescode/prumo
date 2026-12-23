package dev.prumo.release;

/** Linguagens, frameworks e bancos que aparecem no painel de versões, com o identificador no endoflife.date. */
public enum TrackedProduct {

    NODEJS("nodejs", "Node.js", Category.LANGUAGE),
    JAVA("eclipse-temurin", "Java (Eclipse Temurin)", Category.LANGUAGE),
    PYTHON("python", "Python", Category.LANGUAGE),
    GO("go", "Go", Category.LANGUAGE),
    DOTNET("dotnet", ".NET", Category.LANGUAGE),
    PHP("php", "PHP", Category.LANGUAGE),
    KOTLIN("kotlin", "Kotlin", Category.LANGUAGE),
    SPRING_BOOT("spring-boot", "Spring Boot", Category.FRAMEWORK),
    DJANGO("django", "Django", Category.FRAMEWORK),
    REACT("react", "React", Category.FRAMEWORK),
    ANGULAR("angular", "Angular", Category.FRAMEWORK),
    VUE("vue", "Vue", Category.FRAMEWORK),
    NEXTJS("nextjs", "Next.js", Category.FRAMEWORK),
    POSTGRESQL("postgresql", "PostgreSQL", Category.DATABASE),
    MYSQL("mysql", "MySQL", Category.DATABASE);

    public enum Category {
        LANGUAGE, FRAMEWORK, DATABASE
    }

    private final String endOfLifeId;
    private final String displayName;
    private final Category category;

    TrackedProduct(String endOfLifeId, String displayName, Category category) {
        this.endOfLifeId = endOfLifeId;
        this.displayName = displayName;
        this.category = category;
    }

    public String endOfLifeId() {
        return endOfLifeId;
    }

    public String displayName() {
        return displayName;
    }

    public Category category() {
        return category;
    }
}
