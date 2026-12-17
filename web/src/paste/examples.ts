import type { Ecosystem } from '../api/types'

export interface Example {
  label: string
  type: Ecosystem
  content: string
}

// Projetos fictícios com versões antigas de bibliotecas reais, para mostrar o relatório com problemas.
export const EXAMPLES: Example[] = [
  {
    label: 'pom.xml antigo',
    type: 'MAVEN',
    content: `<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>2.7.18</version>
  </parent>

  <groupId>br.com.exemplo</groupId>
  <artifactId>pedidos</artifactId>
  <version>1.4.0</version>

  <dependencies>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    <dependency>
      <groupId>org.apache.logging.log4j</groupId>
      <artifactId>log4j-core</artifactId>
      <version>2.14.1</version>
    </dependency>
    <dependency>
      <groupId>org.apache.commons</groupId>
      <artifactId>commons-text</artifactId>
      <version>1.9</version>
    </dependency>
    <dependency>
      <groupId>com.google.guava</groupId>
      <artifactId>guava</artifactId>
      <version>30.1-jre</version>
    </dependency>
    <dependency>
      <groupId>com.fasterxml.jackson.core</groupId>
      <artifactId>jackson-databind</artifactId>
      <version>2.13.5</version>
    </dependency>
    <dependency>
      <groupId>junit</groupId>
      <artifactId>junit</artifactId>
      <version>4.12</version>
      <scope>test</scope>
    </dependency>
  </dependencies>
</project>
`,
  },
  {
    label: 'package.json antigo',
    type: 'NPM',
    content: `{
  "name": "loja-api",
  "version": "2.3.0",
  "dependencies": {
    "axios": "0.21.1",
    "express": "4.17.1",
    "jsonwebtoken": "8.5.1",
    "lodash": "4.17.20",
    "minimist": "1.2.5",
    "moment": "2.29.1"
  },
  "devDependencies": {
    "eslint": "^8.57.0",
    "jest": "27.5.1",
    "typescript": "4.9.5"
  }
}
`,
  },
]

/** Adivinha o ecossistema pelo primeiro caractere: XML é pom, JSON é package.json. */
export function detectEcosystem(content: string): Ecosystem | null {
  const first = content.trimStart().charAt(0)
  if (first === '<') return 'MAVEN'
  if (first === '{') return 'NPM'
  return null
}
