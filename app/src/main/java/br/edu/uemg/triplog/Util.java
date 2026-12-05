package br.edu.uemg.triplog;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import br.edu.uemg.triplog.Model.MomentoModel;

/** Funções de apoio usadas por várias telas (datas, arquivos e distância). */
public class Util {

    private static final Locale BR = new Locale("pt", "BR");

    /** 25/12/2026 */
    public static String formatarData(long milis) {
        return new SimpleDateFormat("dd/MM/yyyy", BR).format(new Date(milis));
    }

    /** 25/12/2026 às 14:30 */
    public static String formatarDataHora(long milis) {
        return new SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", BR).format(new Date(milis));
    }

    /** 25/12/2026 a 30/12/2026 */
    public static String formatarPeriodo(long inicio, long fim) {
        return formatarData(inicio) + " a " + formatarData(fim);
    }

    /** Nome de arquivo com data e hora, ex.: FOTO_20261225_143000.jpg */
    public static String carimbo() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
    }

    /** Apaga um arquivo do aparelho (foto ou áudio) se o caminho existir. */
    public static void apagarArquivo(String caminho) {
        if (caminho == null) return;
        File f = new File(caminho);
        if (f.exists()) {
            f.delete();
        }
    }

    /**
     * Distância percorrida em metros: soma dos trechos entre momentos consecutivos
     * (em ordem de data) que têm GPS. Usa Location.distanceBetween, que calcula
     * a distância real sobre a esfera terrestre.
     */
    public static float distanciaTotalMetros(List<MomentoModel> momentos) {
        List<MomentoModel> comGps = new ArrayList<>();
        for (MomentoModel m : momentos) {
            if (m.getLatitude() != null && m.getLongitude() != null) {
                comGps.add(m);
            }
        }
        Collections.sort(comGps, new Comparator<MomentoModel>() {
            @Override
            public int compare(MomentoModel a, MomentoModel b) {
                return Long.compare(a.getDataHora(), b.getDataHora());
            }
        });
        float total = 0;
        float[] resultado = new float[1];
        for (int i = 1; i < comGps.size(); i++) {
            MomentoModel a = comGps.get(i - 1);
            MomentoModel b = comGps.get(i);
            Location.distanceBetween(a.getLatitude(), a.getLongitude(),
                    b.getLatitude(), b.getLongitude(), resultado);
            total += resultado[0];
        }
        return total;
    }

    /** 850 m  ou  12,4 km */
    public static String formatarDistancia(float metros) {
        if (metros < 1000) {
            return Math.round(metros) + " m";
        }
        return String.format(BR, "%.1f km", metros / 1000f);
    }

    // =====================================================================
    //  INTERNET, DIREÇÃO E CONFIGURAÇÕES
    // =====================================================================

    /** true se o aparelho está conectado à internet (Wi-Fi ou dados móveis). */
    public static boolean temInternet(Context ctx) {
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network rede = cm.getActiveNetwork();
        if (rede == null) return false;
        NetworkCapabilities nc = cm.getNetworkCapabilities(rede);
        return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** Converte graus (0 a 360) em ponto cardeal: N, NE, L, SE, S, SO, O, NO. */
    public static String cardeal(float graus) {
        String[] direcoes = {"N", "NE", "L", "SE", "S", "SO", "O", "NO"};
        int indice = Math.round(graus / 45f) % 8;
        return direcoes[indice];
    }

    /** Traduz o código de clima da Open-Meteo (padrão WMO) para texto em português. */
    public static String descricaoClima(int codigo) {
        switch (codigo) {
            case 0: return "Céu limpo";
            case 1: return "Predominantemente limpo";
            case 2: return "Parcialmente nublado";
            case 3: return "Nublado";
            case 45: case 48: return "Neblina";
            case 51: case 53: case 55: return "Garoa";
            case 56: case 57: return "Garoa congelante";
            case 61: return "Chuva fraca";
            case 63: return "Chuva moderada";
            case 65: return "Chuva forte";
            case 66: case 67: return "Chuva congelante";
            case 71: case 73: case 75: case 77: return "Neve";
            case 80: case 81: case 82: return "Pancadas de chuva";
            case 85: case 86: return "Pancadas de neve";
            case 95: return "Trovoada";
            case 96: case 99: return "Trovoada com granizo";
            default: return "Tempo variável";
        }
    }

    // --- SharedPreferences: configuração simples (unidade de temperatura) ---

    private static final String PREFS = "triplog_config";

    /** Devolve "C" (Celsius, padrão) ou "F" (Fahrenheit). */
    public static String getUnidadeTemp(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getString("unidade_temp", "C");
    }

    public static void setUnidadeTemp(Context ctx, String unidade) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString("unidade_temp", unidade).apply();
    }

    /** Total gasto na viagem (calculadora de câmbio), guardado em centavos de real. */
    public static long getGastoCentavos(Context ctx, long viagemId) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("gasto_" + viagemId, 0);
    }

    public static void setGastoCentavos(Context ctx, long viagemId, long centavos) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong("gasto_" + viagemId, centavos).apply();
    }
}
