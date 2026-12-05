package br.edu.uemg.triplog;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import org.osmdroid.config.IConfigurationProvider;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import br.edu.uemg.triplog.DAO.TripLogDAO;
import br.edu.uemg.triplog.Model.MomentoModel;
import br.edu.uemg.triplog.Model.ViagemModel;

/**
 * Mapa da viagem com osmdroid (a mesma biblioteca do SmartWalk da aula):
 * um marcador numerado para cada momento com GPS e uma linha (Polyline) ligando
 * os momentos em ordem de data, mostrando o trajeto da viagem.
 */
public class MapaActivity extends AppCompatActivity {

    private MapView mapView;
    private TextView txtMapaVazio;
    private MaterialToolbar toolbar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Configuração recomendada do osmdroid (antes de criar o mapa):
        // guarda o cache dos mapas na pasta do app e identifica o app para o servidor de mapas
        IConfigurationProvider config = Configuration.getInstance();
        config.load(getApplicationContext(),
                getSharedPreferences("osmdroid", MODE_PRIVATE));
        config.setUserAgentValue(getPackageName());
        config.setOsmdroidBasePath(new File(getCacheDir(), "osmdroid"));
        config.setOsmdroidTileCache(new File(getCacheDir(), "osmdroid/tiles"));

        setContentView(R.layout.activity_mapa);

        ViagemModel viagem = (ViagemModel) getIntent().getSerializableExtra("viagem");
        if (viagem == null) {
            finish();
            return;
        }

        toolbar = findViewById(R.id.toolbar);
        mapView = findViewById(R.id.mapView);
        txtMapaVazio = findViewById(R.id.txtMapaVazio);

        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setTitle(viagem.getNome());

        mapView.setTileSource(TileSourceFactory.MAPNIK);   // mapa do OpenStreetMap
        mapView.setMultiTouchControls(true);               // zoom com dois dedos

        desenharMomentos(viagem);
    }

    private void desenharMomentos(ViagemModel viagem) {
        TripLogDAO dao = new TripLogDAO(this);
        List<MomentoModel> todos = dao.listarMomentos(viagem.getId(), "");

        // Só os momentos com GPS, do mais antigo para o mais novo
        List<MomentoModel> comGps = new ArrayList<>();
        for (MomentoModel m : todos) {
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

        if (comGps.isEmpty()) {
            txtMapaVazio.setVisibility(View.VISIBLE);
            mapView.getController().setZoom(4.0);
            mapView.getController().setCenter(new GeoPoint(-15.78, -47.93));  // centro do Brasil
            return;
        }

        float distancia = Util.distanciaTotalMetros(comGps);
        toolbar.setSubtitle(comGps.size() + " local(is)  •  " + Util.formatarDistancia(distancia));

        // Linha do trajeto (adicionada primeiro, para ficar por baixo dos marcadores)
        List<GeoPoint> pontos = new ArrayList<>();
        for (MomentoModel m : comGps) {
            pontos.add(new GeoPoint(m.getLatitude(), m.getLongitude()));
        }
        if (pontos.size() > 1) {
            Polyline linha = new Polyline();
            linha.setPoints(pontos);
            linha.getOutlinePaint().setColor(Color.parseColor("#FB8C00"));   // laranja
            linha.getOutlinePaint().setStrokeWidth(10f);
            mapView.getOverlays().add(linha);
        }

        // Um marcador numerado por momento
        int numero = 1;
        for (MomentoModel m : comGps) {
            Marker marcador = new Marker(mapView);
            marcador.setPosition(new GeoPoint(m.getLatitude(), m.getLongitude()));
            marcador.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            marcador.setTitle(numero + ". " + m.getTitulo());
            String detalhe = Util.formatarDataHora(m.getDataHora());
            if (m.getEndereco() != null) detalhe += "\n" + m.getEndereco();
            marcador.setSnippet(detalhe);   // aparece ao tocar no marcador
            mapView.getOverlays().add(marcador);
            numero++;
        }

        // Enquadra o mapa para mostrar todos os pontos
        if (pontos.size() == 1) {
            mapView.getController().setZoom(16.0);
            mapView.getController().setCenter(pontos.get(0));
        } else {
            final BoundingBox caixa = BoundingBox.fromGeoPoints(pontos);
            // O mapa só sabe seu tamanho depois de desenhado; por isso esperamos o primeiro layout
            mapView.addOnFirstLayoutListener((v, left, top, right, bottom) ->
                    mapView.zoomToBoundingBox(caixa, false, 120));
        }
    }

    // O MapView precisa saber quando a tela pausa/retoma para cuidar do cache e da memória
    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapView != null) mapView.onPause();
    }
}
