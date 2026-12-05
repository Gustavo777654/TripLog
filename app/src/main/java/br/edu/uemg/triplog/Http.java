package br.edu.uemg.triplog;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Faz requisições GET na internet com HttpURLConnection (classe do próprio Java/Android).
 * ATENÇÃO: rede NUNCA pode rodar na thread principal (o Android lança
 * NetworkOnMainThreadException). Por isso quem chama usa uma Thread.
 */
public class Http {

    /** Baixa o texto (JSON) do endereço. Lança IOException se der erro ou se o código HTTP não for 200. */
    public static String get(String endereco) throws IOException {
        HttpURLConnection conexao = (HttpURLConnection) new URL(endereco).openConnection();
        try {
            conexao.setRequestMethod("GET");
            conexao.setConnectTimeout(10000);   // 10 s para conectar
            conexao.setReadTimeout(10000);      // 10 s para ler a resposta
            // A Wikipédia exige que o app se identifique
            conexao.setRequestProperty("User-Agent", "TripLog/1.0 (trabalho academico UEMG Passos)");
            conexao.setRequestProperty("Accept", "application/json");

            int codigo = conexao.getResponseCode();
            if (codigo != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + codigo);
            }

            StringBuilder texto = new StringBuilder();
            try (BufferedReader leitor = new BufferedReader(
                    new InputStreamReader(conexao.getInputStream(), "UTF-8"))) {
                String linha;
                while ((linha = leitor.readLine()) != null) {
                    texto.append(linha);
                }
            }
            return texto.toString();
        } finally {
            conexao.disconnect();
        }
    }
}
