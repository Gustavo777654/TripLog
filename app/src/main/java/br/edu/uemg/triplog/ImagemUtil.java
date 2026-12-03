package br.edu.uemg.triplog;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.util.LruCache;

import java.io.File;

/**
 * Carrega fotos de forma segura para a memória: lê só o tamanho primeiro e depois
 * "encolhe" a imagem (inSampleSize). Foto de câmera é enorme e pode estourar a memória.
 * Também corrige a rotação usando os dados EXIF da foto.
 */
public class ImagemUtil {

    // Guarda miniaturas já prontas, para a lista não decodificar a mesma foto toda hora
    private static final LruCache<String, Bitmap> cache = new LruCache<>(40);

    /** Carrega a foto com largura máxima "larguraMax" (em pixels). Devolve null se não existir. */
    public static Bitmap carregar(String caminho, int larguraMax) {
        if (caminho == null || !new File(caminho).exists()) return null;

        // 1) só descobre as dimensões, sem carregar os pixels
        BitmapFactory.Options opcoes = new BitmapFactory.Options();
        opcoes.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(caminho, opcoes);

        // 2) escolhe o fator de redução (potência de 2)
        int amostra = 1;
        while (opcoes.outWidth / (amostra * 2) >= larguraMax) {
            amostra *= 2;
        }

        // 3) carrega de verdade, já reduzida
        opcoes.inJustDecodeBounds = false;
        opcoes.inSampleSize = amostra;
        Bitmap bmp = BitmapFactory.decodeFile(caminho, opcoes);
        if (bmp == null) return null;

        return corrigirRotacao(bmp, caminho);
    }

    /** Miniatura para a lista (com cache). */
    public static Bitmap miniatura(String caminho, int lado) {
        if (caminho == null) return null;
        String chave = caminho + "#" + lado;
        Bitmap pronto = cache.get(chave);
        if (pronto != null) return pronto;
        Bitmap bmp = carregar(caminho, lado);
        if (bmp != null) cache.put(chave, bmp);
        return bmp;
    }

    /** Muitas câmeras gravam a foto "deitada" e anotam a rotação no EXIF; aqui giramos de volta. */
    private static Bitmap corrigirRotacao(Bitmap bmp, String caminho) {
        try {
            ExifInterface exif = new ExifInterface(caminho);
            int orientacao = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int graus = 0;
            if (orientacao == ExifInterface.ORIENTATION_ROTATE_90) graus = 90;
            else if (orientacao == ExifInterface.ORIENTATION_ROTATE_180) graus = 180;
            else if (orientacao == ExifInterface.ORIENTATION_ROTATE_270) graus = 270;
            if (graus == 0) return bmp;

            Matrix matriz = new Matrix();
            matriz.postRotate(graus);
            return Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), matriz, true);
        } catch (Exception e) {
            return bmp;
        }
    }
}
