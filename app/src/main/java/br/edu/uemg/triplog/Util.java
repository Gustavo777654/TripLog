package br.edu.uemg.triplog;

import android.location.Location;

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
}
