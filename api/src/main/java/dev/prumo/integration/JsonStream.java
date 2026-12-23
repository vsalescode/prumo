package dev.prumo.integration;

import java.io.InputStream;
import java.net.URI;
import java.util.Optional;
import java.util.function.Function;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/**
 * GET de um JSON entregue a quem lê em streaming. Só o 404 vira vazio ("não existe"); qualquer outra resposta fora
 * de 2xx é falha, para não confundir um registro que não respondeu direito com um pacote apagado.
 */
final class JsonStream {

    private JsonStream() {
    }

    static <T> Optional<T> get(RestClient rest, URI uri, Function<InputStream, T> reader) {
        return rest.get().uri(uri).accept(MediaType.APPLICATION_JSON).exchange((request, response) -> {
            HttpStatusCode status = response.getStatusCode();
            if (status.value() == 404) {
                return Optional.empty();
            }
            if (status.is5xxServerError()) {
                throw HttpServerErrorException.create(status, status.toString(), response.getHeaders(), null, null);
            }
            if (!status.is2xxSuccessful()) {
                throw HttpClientErrorException.create(status, status.toString(), response.getHeaders(), null, null);
            }
            return Optional.of(reader.apply(response.getBody()));
        });
    }
}
