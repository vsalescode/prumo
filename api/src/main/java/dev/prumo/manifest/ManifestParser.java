package dev.prumo.manifest;

import java.util.List;

/** Lê o conteúdo de um manifesto e devolve as dependências declaradas. */
public interface ManifestParser {

    Ecosystem ecosystem();

    /**
     * @param content conteúdo bruto do arquivo
     * @return dependências na ordem em que aparecem
     * @throws InvalidManifestException se o conteúdo estiver vazio ou malformado
     */
    List<Dependency> parse(String content);
}
