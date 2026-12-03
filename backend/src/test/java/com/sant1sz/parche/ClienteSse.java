package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Cliente de Server-Sent Events para las pruebas: abre la conexión con una cookie y lee los eventos
 * en un hilo aparte. Los comentarios (latidos) solo se cuentan.
 */
final class ClienteSse implements AutoCloseable {

    record Evento(String nombre, String datos) {
    }

    /** Marca el final de la conexión en la cola de eventos. */
    private static final Evento FIN_DE_CONEXION = new Evento("<fin de la conexión>", "");

    private final HttpResponse<Stream<String>> respuesta;
    private final BlockingQueue<Evento> eventos = new LinkedBlockingQueue<>();
    private final AtomicInteger latidos = new AtomicInteger();
    private final List<Evento> vistos = new ArrayList<>();
    private volatile boolean terminada;

    private ClienteSse(HttpResponse<Stream<String>> respuesta) {
        this.respuesta = respuesta;
        if (respuesta.statusCode() == 200) {
            Thread.ofVirtual().start(this::leer);
        } else {
            respuesta.body().close();
            terminada = true;
        }
    }

    static ClienteSse abrir(HttpClient http, String url, String cookie) throws Exception {
        HttpRequest.Builder peticion = HttpRequest.newBuilder(URI.create(url))
                .header("Accept", "text/event-stream")
                .timeout(Duration.ofSeconds(10))
                .GET();
        if (cookie != null) {
            peticion.header("Cookie", cookie);
        }
        CompletableFuture<HttpResponse<Stream<String>>> futuro =
                http.sendAsync(peticion.build(), HttpResponse.BodyHandlers.ofLines());
        return new ClienteSse(futuro.get(10, TimeUnit.SECONDS));
    }

    int estado() {
        return respuesta.statusCode();
    }

    HttpResponse<Stream<String>> respuesta() {
        return respuesta;
    }

    int latidos() {
        return latidos.get();
    }

    private void leer() {
        String nombre = "message";
        StringBuilder datos = new StringBuilder();
        try (Stream<String> lineas = respuesta.body()) {
            for (String linea : (Iterable<String>) lineas::iterator) {
                if (linea.startsWith(":")) {
                    latidos.incrementAndGet();
                } else if (linea.startsWith("event:")) {
                    nombre = linea.substring(6).trim();
                } else if (linea.startsWith("data:")) {
                    datos.append(linea.substring(5).trim());
                } else if (linea.isEmpty() && !datos.isEmpty()) {
                    eventos.add(new Evento(nombre, datos.toString()));
                    nombre = "message";
                    datos.setLength(0);
                }
            }
        } catch (RuntimeException cerradaDeEsteLado) {
            // close() cancela la lectura.
        } finally {
            terminada = true;
            eventos.add(FIN_DE_CONEXION);
        }
    }

    /** Espera el evento con ese nombre (saltando los demás). Falla si no llega a tiempo. */
    Evento esperar(String nombre, Duration limite) throws InterruptedException {
        for (Evento visto : vistos) {
            if (visto.nombre().equals(nombre)) {
                vistos.remove(visto);
                return visto;
            }
        }
        long hasta = System.nanoTime() + limite.toNanos();
        while (true) {
            Evento evento = eventos.poll(Math.max(0, hasta - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (evento == null) {
                break;
            }
            if (evento.nombre().equals(nombre)) {
                return evento;
            }
            if (evento == FIN_DE_CONEXION) {
                eventos.add(FIN_DE_CONEXION);
                break;
            }
            vistos.add(evento);
        }
        throw new AssertionError("No llegó el evento \"" + nombre + "\" en " + limite + ". Llegaron: " + vistos);
    }

    /** Durante ese tiempo (y entre lo que ya llegó) no hay ningún evento con ese nombre. */
    void sinEvento(String nombre, Duration durante) throws InterruptedException {
        assertThat(vistos).extracting(Evento::nombre).doesNotContain(nombre);
        long hasta = System.nanoTime() + durante.toNanos();
        while (true) {
            Evento evento = eventos.poll(Math.max(0, hasta - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (evento == null) {
                return;
            }
            if (evento == FIN_DE_CONEXION) {
                eventos.add(FIN_DE_CONEXION);
                return;
            }
            assertThat(evento.nombre()).as("no debía llegar el evento").isNotEqualTo(nombre);
            vistos.add(evento);
        }
    }

    /** Olvida lo que llegó hasta ahora (menos el fin de la conexión, si ya pasó). */
    void descartarPendientes() {
        vistos.clear();
        List<Evento> pendientes = new ArrayList<>();
        eventos.drainTo(pendientes);
        if (pendientes.contains(FIN_DE_CONEXION)) {
            eventos.add(FIN_DE_CONEXION);
        }
    }

    /** Espera a que el servidor cierre la conexión. */
    void esperarCierre(Duration limite) throws InterruptedException {
        esperar(FIN_DE_CONEXION.nombre(), limite);
    }

    boolean terminada() {
        return terminada;
    }

    @Override
    public void close() {
        respuesta.body().close();
    }
}
