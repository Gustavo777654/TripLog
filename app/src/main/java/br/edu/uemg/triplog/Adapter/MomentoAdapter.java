package br.edu.uemg.triplog.Adapter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.List;

import br.edu.uemg.triplog.ImagemUtil;
import br.edu.uemg.triplog.Model.MomentoModel;
import br.edu.uemg.triplog.R;
import br.edu.uemg.triplog.Util;

/**
 * Adapter da lista de momentos (layout item_momento.xml).
 * Mostra a miniatura da foto (ou um ícone, se não tiver foto) e marcas 📍 (GPS) e 🎤 (áudio).
 */
public class MomentoAdapter extends ArrayAdapter<MomentoModel> {

    public MomentoAdapter(@NonNull Context context, @NonNull List<MomentoModel> momentos) {
        super(context, 0, momentos);
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext())
                    .inflate(R.layout.item_momento, parent, false);
        }
        MomentoModel m = getItem(position);

        TextView txtTitulo = convertView.findViewById(R.id.txtTitulo);
        TextView txtDataHora = convertView.findViewById(R.id.txtDataHora);
        TextView txtTexto = convertView.findViewById(R.id.txtTexto);
        ImageView imgMiniatura = convertView.findViewById(R.id.imgMiniatura);

        txtTitulo.setText(m.getTitulo());

        // Data/hora + marcas dos recursos registrados
        String marcas = "";
        if (m.getLatitude() != null) marcas += "   📍";
        if (m.getAudioCaminho() != null) marcas += "   🎤";
        txtDataHora.setText(Util.formatarDataHora(m.getDataHora()) + marcas);

        String texto = m.getTexto();
        if (texto == null || texto.trim().isEmpty()) {
            txtTexto.setVisibility(View.GONE);
        } else {
            txtTexto.setVisibility(View.VISIBLE);
            txtTexto.setText(texto);
        }

        // Miniatura: como a linha é reaproveitada, os DOIS casos precisam ajustar o ImageView
        Bitmap foto = ImagemUtil.miniatura(m.getFotoCaminho(), 160);
        if (foto != null) {
            imgMiniatura.setImageTintList(null);          // sem cor sobre a foto
            imgMiniatura.setPadding(0, 0, 0, 0);
            imgMiniatura.setImageBitmap(foto);
        } else {
            int pad = (int) (18 * getContext().getResources().getDisplayMetrics().density);
            imgMiniatura.setPadding(pad, pad, pad, pad);
            imgMiniatura.setImageResource(R.drawable.ic_photo);
            imgMiniatura.setImageTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(getContext(), R.color.azul)));
        }
        return convertView;
    }
}
