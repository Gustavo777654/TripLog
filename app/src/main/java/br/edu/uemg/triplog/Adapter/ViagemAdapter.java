package br.edu.uemg.triplog.Adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

import br.edu.uemg.triplog.Model.ViagemModel;
import br.edu.uemg.triplog.R;
import br.edu.uemg.triplog.Util;

/**
 * Adapter: liga a lista de ViagemModel ao ListView.
 * Para cada viagem, o ListView chama getView() e nós preenchemos o layout item_viagem.xml.
 */
public class ViagemAdapter extends ArrayAdapter<ViagemModel> {

    public ViagemAdapter(@NonNull Context context, @NonNull List<ViagemModel> viagens) {
        super(context, 0, viagens);
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        // Reaproveita a linha antiga (convertView) quando possível, para o scroll ficar leve
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext())
                    .inflate(R.layout.item_viagem, parent, false);
        }
        ViagemModel v = getItem(position);

        TextView txtNome = convertView.findViewById(R.id.txtNome);
        TextView txtDestino = convertView.findViewById(R.id.txtDestino);
        TextView txtPeriodo = convertView.findViewById(R.id.txtPeriodo);
        TextView txtQtd = convertView.findViewById(R.id.txtQtd);

        txtNome.setText(v.getNome());
        txtDestino.setText(v.getDestino());
        txtPeriodo.setText(Util.formatarPeriodo(v.getDataInicio(), v.getDataFim()));
        int qtd = v.getQtdMomentos();
        txtQtd.setText(qtd == 1 ? "1 momento" : qtd + " momentos");
        return convertView;
    }
}
