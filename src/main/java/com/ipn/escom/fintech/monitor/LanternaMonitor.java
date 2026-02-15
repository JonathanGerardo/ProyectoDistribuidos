package com.ipn.escom.fintech.monitor;

import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.TextGraphics;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.screen.Screen;
import com.googlecode.lanterna.screen.TerminalScreen;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;
import com.googlecode.lanterna.terminal.Terminal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

public class LanternaMonitor {

    // Clase interna para representar cada microservicio
    static class Servicio {
        String nombre;
        String ip;
        String puerto;
        double usoCpu; // -1 = DOWN/N-A

        public Servicio(String nombre, String ip, String puerto) {
            this.nombre = nombre;
            this.ip = ip;
            this.puerto = puerto;
            this.usoCpu = -1.0;
        }
    }

    public static void main(String[] args) {
        // 1) Intervalo de actualización (argumento n)
        int intervaloSegundos = 2;
        if (args.length > 0) {
            try {
                intervaloSegundos = Integer.parseInt(args[0]);
                if (intervaloSegundos <= 0) intervaloSegundos = 2;
            } catch (NumberFormatException e) {
                System.err.println("El argumento debe ser un número entero. Usando defecto: 2s");
            }
        }
        long intervaloMillis = intervaloSegundos * 1000L;

        // 2) Lista de servicios (ajusta IP/puertos a los reales que responden /status)
        List<Servicio> servicios = new ArrayList<>();
        servicios.add(new Servicio("AuthService", "136.113.242.249", "8081"));
        servicios.add(new Servicio("AuditService", "34.68.114.212", "8084"));
        servicios.add(new Servicio("AccountService", "35.209.52.20", "80"));
        servicios.add(new Servicio("TransactionService", "35.208.57.14", "80"));

        Screen screen = null;

        try {
            // --- CONFIGURACIÓN LANTERNA ---
            DefaultTerminalFactory factory = new DefaultTerminalFactory();
            factory.setPreferTerminalEmulator(true); // Windows (Swing)

            Terminal terminal = factory.createTerminal();
            screen = new TerminalScreen(terminal);

            screen.startScreen();
            screen.setCursorPosition(null);

            TextGraphics tg = screen.newTextGraphics();

            long ultimaActualizacion = 0;
            boolean necesitaRedibujar = true;

            // --- BUCLE PRINCIPAL ---
            while (true) {
                long tiempoActual = System.currentTimeMillis();

                // Entrada no bloqueante
                KeyStroke keyStroke = screen.pollInput();
                if (keyStroke != null) {
                    if (keyStroke.getKeyType() == KeyType.Escape ||
                            (keyStroke.getKeyType() == KeyType.Character &&
                                    (keyStroke.getCharacter() == 'q' || keyStroke.getCharacter() == 'Q'))) {
                        break;
                    }
                    if (keyStroke.getKeyType() == KeyType.EOF) break;
                }

                // Actualización de datos
                if (tiempoActual - ultimaActualizacion >= intervaloMillis) {
                    for (Servicio s : servicios) {
                        Double cpu = fetchCpuFromStatus(s);
                        s.usoCpu = (cpu == null) ? -1.0 : cpu;
                    }
                    ultimaActualizacion = tiempoActual;
                    necesitaRedibujar = true;
                }

                // Dibujado
                if (necesitaRedibujar) {
                    TerminalSize size = screen.getTerminalSize();

                    // Fondo azul
                    tg.setBackgroundColor(TextColor.ANSI.BLUE);
                    tg.fillRectangle(new TerminalPosition(0, 0), size, ' ');

                    // Título
                    tg.setForegroundColor(TextColor.ANSI.WHITE);
                    tg.enableModifiers(SGR.BOLD);
                    tg.putString(2, 1, "SISTEMA FINANCIERO - MONITOR DE RECURSOS");
                    tg.disableModifiers(SGR.BOLD);

                    String infoIntervalo = "Actualizando cada: " + intervaloSegundos + " segs";
                    tg.putString(Math.max(2, size.getColumns() - infoIntervalo.length() - 2), 1, infoIntervalo);

                    // Cabecera
                    int startY = 4;
                    tg.setBackgroundColor(TextColor.ANSI.CYAN);
                    tg.setForegroundColor(TextColor.ANSI.BLACK);
                    tg.putString(2, startY, String.format("%-20s %-20s %-10s %-15s", "SERVICIO", "IP", "PUERTO", "USO CPU"));

                    // Filas
                    DecimalFormat df = new DecimalFormat("0.00");
                    int y = startY + 1;

                    for (Servicio s : servicios) {
                        // Zebra
                        if (y % 2 == 0) tg.setBackgroundColor(TextColor.ANSI.BLACK);
                        else tg.setBackgroundColor(TextColor.Factory.fromString("#333333"));

                        // Texto/estado
                        String cpuText;
                        if (s.usoCpu < 0) {
                            tg.setForegroundColor(TextColor.ANSI.WHITE);
                            cpuText = "DOWN";
                        } else {
                            if (s.usoCpu > 80.0) tg.setForegroundColor(TextColor.ANSI.RED);
                            else if (s.usoCpu > 50.0) tg.setForegroundColor(TextColor.ANSI.YELLOW);
                            else tg.setForegroundColor(TextColor.ANSI.GREEN);

                            cpuText = df.format(s.usoCpu) + "%";
                        }

                        String linea = String.format("%-20s %-20s %-10s %s",
                                s.nombre, s.ip, s.puerto, cpuText);

                        // Relleno al final de la línea para limpiar restos
                        int usableWidth = Math.max(0, size.getColumns() - 4);
                        if (linea.length() > usableWidth) {
                            linea = linea.substring(0, usableWidth);
                        } else {
                            linea = linea + " ".repeat(usableWidth - linea.length());
                        }

                        tg.putString(2, y, linea);
                        y++;
                    }

                    // Footer
                    tg.setBackgroundColor(TextColor.ANSI.BLUE);
                    tg.setForegroundColor(TextColor.ANSI.WHITE);
                    String footer = "Presiona [ESC] o [Q] para cerrar el monitor.";
                    tg.putString(2, Math.max(0, size.getRows() - 2), footer);

                    screen.refresh();
                    necesitaRedibujar = false;
                }

                // Pausa corta
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ignore) {
                }
            }

        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            if (screen != null) {
                try {
                    screen.stopScreen();
                    screen.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    /**
     * Consulta /status y obtiene el campo "cpu" del JSON.
     * Devuelve null si no hay respuesta / no hay cpu / error.
     */
    private static Double fetchCpuFromStatus(Servicio s) {
        String urlStr = "http://" + s.ip + ":" + s.puerto + "/status";
        HttpURLConnection conn = null;

        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(1500);

            int code = conn.getResponseCode();
            if (code != 200) return null;

            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);

                String json = sb.toString();

                // Parseo simple del campo "cpu":
                int idx = json.indexOf("\"cpu\":");
                if (idx < 0) return null;

                int start = idx + "\"cpu\":".length();
                int end = start;
                while (end < json.length() && ("0123456789.-".indexOf(json.charAt(end)) >= 0)) end++;

                String cpuStr = json.substring(start, end).trim();
                double cpu = Double.parseDouble(cpuStr);

                // Sanitizar rango
                if (cpu < 0) cpu = 0;
                if (cpu > 100) cpu = 100;

                return cpu;
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
