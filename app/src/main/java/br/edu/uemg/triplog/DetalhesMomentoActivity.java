package br.edu.uemg.triplog;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.Locale;

import br.edu.uemg.triplog.DAO.TripLogDAO;
import br.edu.uemg.triplog.Model.MomentoModel;

/**
 * Detalhes de um momento. Recebe só o id pela Intent e busca o momento no banco,
 * assim, depois de editar, a tela sempre mostra os dados atualizados (onResume).
 * Mostra: foto grande, texto, local, nota de voz (MediaPlayer) e botão "Ver no mapa".
 */
public class DetalhesMomentoActivity extends AppCompatActivity {

    private TextView txtTitulo, txtDataHora, txtTexto, txtLocal, txtDirecao, txtClima;
    private ImageView imgFoto;
    private MaterialButton btnEditar, btnExcluir, btnMapa, btnBussola, btnAudio;
    private MaterialToolbar toolbar;

    private TripLogDAO dao;
    private long momentoId;
    private MomentoModel momento;
    private MediaPlayer player;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detalhes_momento);

        dao = new TripLogDAO(this);
        momentoId = getIntent().getLongExtra("momento_id", 0);

        toolbar = findViewById(R.id.toolbar);
        txtTitulo = findViewById(R.id.txtTitulo);
        txtDataHora = findViewById(R.id.txtDataHora);
        txtTexto = findViewById(R.id.txtTexto);
        txtLocal = findViewById(R.id.txtLocal);
        txtDirecao = findViewById(R.id.txtDirecao);
        txtClima = findViewById(R.id.txtClima);
        imgFoto = findViewById(R.id.imgFoto);
        btnEditar = findViewById(R.id.btnEditar);
        btnExcluir = findViewById(R.id.btnExcluir);
        btnMapa = findViewById(R.id.btnMapa);
        btnBussola = findViewById(R.id.btnBussola);
        btnAudio = findViewById(R.id.btnAudio);

        toolbar.setNavigationOnClickListener(v -> finish());

        btnEditar.setOnClickListener(v -> {
            if (momento == null) return;
            Intent intent = new Intent(this, MomentoFormActivity.class);
            intent.putExtra("viagem_id", momento.getViagemId());
            intent.putExtra("momento", momento);
            startActivity(intent);
        });

        btnExcluir.setOnClickListener(v -> {
            if (momento == null) return;
            new AlertDialog.Builder(this)
                    .setTitle("Excluir momento")
                    .setMessage("Excluir \"" + momento.getTitulo() + "\"?")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Excluir", (dialog, which) -> {
                        pararAudio();
                        if (dao.excluirMomento(momento)) {
                            Toast.makeText(this, "Momento excluído", Toast.LENGTH_SHORT).show();
                            finish();
                        } else {
                            Toast.makeText(this, "Erro: " + dao.msmErro, Toast.LENGTH_LONG).show();
                        }
                    })
                    .show();
        });

        btnMapa.setOnClickListener(v -> abrirNoMapa());
        btnAudio.setOnClickListener(v -> alternarAudio());
        btnBussola = findViewById(R.id.btnBussola);
        btnBussola.setOnClickListener(v -> {
            if (momento == null || momento.getLatitude() == null || momento.getLongitude() == null) return;
            Intent intent = new Intent(this, BussolaActivity.class);
            intent.putExtra("latitude", momento.getLatitude());
            intent.putExtra("longitude", momento.getLongitude());
            intent.putExtra("titulo", momento.getTitulo());
            startActivity(intent);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        momento = dao.buscarMomento(momentoId);
        if (momento == null) {   // foi excluído
            finish();
            return;
        }
        mostrar();
    }

    @Override
    protected void onPause() {
        super.onPause();
        pararAudio();
    }

    /** Preenche a tela com os dados do momento. Campos vazios mostram "não registrado". */
    private void mostrar() {
        txtTitulo.setText(momento.getTitulo());
        txtDataHora.setText(Util.formatarDataHora(momento.getDataHora()));

        String texto = momento.getTexto();
        txtTexto.setText(texto == null || texto.isEmpty() ? "(sem texto)" : texto);

        // Foto em tamanho grande (só aparece se o momento tiver foto)
        Bitmap foto = ImagemUtil.carregar(momento.getFotoCaminho(), 1080);
        if (foto != null) {
            imgFoto.setImageBitmap(foto);
            imgFoto.setVisibility(View.VISIBLE);
        } else {
            imgFoto.setVisibility(View.GONE);
        }

        // Local (GPS)
        boolean temGps = momento.getLatitude() != null && momento.getLongitude() != null;
        if (temGps) {
            String end = momento.getEndereco() != null ? momento.getEndereco() + "\n" : "";
            txtLocal.setText("📍 " + end + String.format(Locale.US, "%.5f, %.5f",
                    momento.getLatitude(), momento.getLongitude()));
        } else {
            txtLocal.setText("📍 Local: não registrado");
        }
        btnMapa.setVisibility(temGps ? View.VISIBLE : View.GONE);
        btnBussola.setVisibility(temGps ? View.VISIBLE : View.GONE);

        // Nota de voz
        btnAudio.setVisibility(momento.getAudioCaminho() != null ? View.VISIBLE : View.GONE);

        // Direção (bússola) - preenchido na etapa 6
        if (momento.getDirecaoGraus() != null) {
            txtDirecao.setText("🧭 Direção: " + Math.round(momento.getDirecaoGraus()) + "° "
                    + (momento.getDirecaoCardeal() != null ? momento.getDirecaoCardeal() : ""));
        } else {
            txtDirecao.setText("🧭 Direção: não registrada");
        }

        // Clima (internet) - preenchido na etapa 7
        txtClima.setText(momento.getClima() != null
                ? "⛅ " + momento.getClima() : "⛅ Clima: não registrado");
    }

    /**
     * Abre o local no Google Maps por Intent (geo:). Se o Google Maps não estiver
     * instalado (comum em emulador sem Play Store), tenta qualquer app de mapas
     * e, por último, o navegador.
     */
    private void abrirNoMapa() {
        double lat = momento.getLatitude();
        double lon = momento.getLongitude();
        String coord = String.format(Locale.US, "%.6f,%.6f", lat, lon);
        Uri geo = Uri.parse("geo:" + coord + "?q=" + coord + "(" + Uri.encode(momento.getTitulo()) + ")");

        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, geo);
            intent.setPackage("com.google.android.apps.maps");   // prefere o Google Maps
            startActivity(intent);
            return;
        } catch (ActivityNotFoundException e) {
            // segue para a próxima opção
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, geo));   // qualquer app de mapas
            return;
        } catch (ActivityNotFoundException e) {
            // segue para o navegador
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=" + coord)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Nenhum app encontrado para abrir o mapa.", Toast.LENGTH_LONG).show();
        }
    }

    // ---------------- Nota de voz (MediaPlayer) ----------------

    private void alternarAudio() {
        if (player != null) {
            pararAudio();
            return;
        }
        String caminho = momento.getAudioCaminho();
        if (caminho == null) return;
        try {
            player = new MediaPlayer();
            player.setDataSource(caminho);
            player.prepare();
            player.setOnCompletionListener(mp -> pararAudio());   // terminou sozinho
            player.start();
            btnAudio.setText("Parar");
            btnAudio.setIconResource(R.drawable.ic_stop);
        } catch (Exception e) {
            pararAudio();
            Toast.makeText(this, "Não foi possível tocar o áudio.", Toast.LENGTH_SHORT).show();
        }
    }

    private void pararAudio() {
        if (player != null) {
            player.release();
            player = null;
        }
        btnAudio.setText("Ouvir nota de voz");
        btnAudio.setIconResource(R.drawable.ic_play);
    }
}
