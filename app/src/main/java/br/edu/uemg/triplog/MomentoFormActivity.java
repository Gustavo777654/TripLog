package br.edu.uemg.triplog;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

import org.json.JSONObject;

import br.edu.uemg.triplog.DAO.TripLogDAO;
import br.edu.uemg.triplog.Model.MomentoModel;

/**
 * Formulário de momento (criar ou editar). Aqui moram 3 recursos do aparelho:
 *  - GPS:       LocationManager (latitude/longitude) + Geocoder (endereço aproximado)
 *  - Câmera:    Intent ACTION_IMAGE_CAPTURE + FileProvider (foto em arquivo)
 *  - Microfone: MediaRecorder (gravar), MediaPlayer (ouvir) e getMaxAmplitude (volume)
 * Antes de cada recurso, o app EXPLICA e PEDE a permissão em tempo de execução.
 */
public class MomentoFormActivity extends AppCompatActivity implements LocationListener {

    // Códigos para identificar cada pedido de permissão / retorno de Activity
    private static final int REQ_LOCALIZACAO = 10;
    private static final int REQ_CAMERA = 11;
    private static final int REQ_MICROFONE = 12;
    private static final int REQ_FOTO = 20;

    private static final long TEMPO_MAX_GPS = 30000;   // desiste da busca de GPS após 30 s

    // Componentes da tela
    private TextInputEditText edtTitulo, edtTexto;
    private TextView txtDataHora, txtLocalizacao, txtAudio, txtClima;
    private TextView txtDirecaoAgora, txtGiroscopio, txtDirecaoSalva;
    private MaterialButton btnDirecao;
    private ProgressBar progressGiro;
    private ImageView imgFoto;
    private ProgressBar progressVolume;
    private MaterialButton btnSalvar, btnLocalizar, btnFoto, btnGravar, btnOuvir;
    private MaterialToolbar toolbar;

    private TripLogDAO dao;
    private MomentoModel momento;        // o momento em edição (sempre existe; novo = id 0)
    private boolean novo;                // true = ainda não foi salvo no banco
    private String fotoOriginal;         // caminho da foto que já estava salva (para apagar se trocar)
    private String audioOriginal;        // idem para o áudio
    private boolean salvou = false;

    private final Handler handler = new Handler(Looper.getMainLooper());

    // --- Bússola e giroscópio (SensorManager) ---
    private SensorManager sensorManager;
    private Sensor sensorRotacao;       // bússola (rotation vector)
    private Sensor sensorGiroscopio;    // giroscópio
    private float azimuteMagnetico = 0f;
    private boolean temAzimute = false;
    private float declinacao = 0f;      // correção do norte magnético para o verdadeiro

    private final SensorEventListener ouvinteSensores = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
                float[] matriz = new float[9];
                float[] orientacao = new float[3];
                SensorManager.getRotationMatrixFromVector(matriz, event.values);
                SensorManager.getOrientation(matriz, orientacao);
                float azimute = (float) Math.toDegrees(orientacao[0]);
                azimute = (azimute + 360f) % 360f;

                if (!temAzimute) {
                    azimuteMagnetico = azimute;
                    temAzimute = true;
                } else {
                    // suaviza o tremor da leitura, cuidando da virada 359° -> 0°
                    float dif = azimute - azimuteMagnetico;
                    if (dif > 180f) dif -= 360f;
                    if (dif < -180f) dif += 360f;
                    azimuteMagnetico = (azimuteMagnetico + 0.2f * dif + 360f) % 360f;
                }
                float graus = azimuteVerdadeiro();
                txtDirecaoAgora.setText(String.format(Locale.getDefault(),
                        "🧭 Apontando para %.0f° (%s)", graus, Util.cardeal(graus)));

            } else if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
                // Giroscópio: velocidade de giro nos 3 eixos (rad/s) -> graus por segundo
                float x = event.values[0], y = event.values[1], z = event.values[2];
                float grausPorSegundo = (float) Math.toDegrees(Math.sqrt(x * x + y * y + z * z));
                txtGiroscopio.setText(String.format(Locale.getDefault(),
                        "Giroscópio (giro do celular): %.0f °/s", grausPorSegundo));
                progressGiro.setProgress(Math.min(100, (int) (grausPorSegundo / 2f)));
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) { }
    };

    // --- GPS ---
    private LocationManager locationManager;
    private boolean buscandoGps = false;
    private final Runnable timeoutGps = new Runnable() {
        @Override
        public void run() {
            if (buscandoGps) {
                pararLocalizacao();
                atualizarTextoLocal();
                Toast.makeText(MomentoFormActivity.this,
                        "Não consegui o sinal de GPS. Vá para um local aberto e tente de novo.",
                        Toast.LENGTH_LONG).show();
            }
        }
    };

    // --- Câmera ---
    private String fotoPendente;         // arquivo criado para a câmera preencher

    // --- Microfone ---
    private MediaRecorder gravador;
    private MediaPlayer player;
    private boolean gravando = false;
    private String audioGravando;        // arquivo da gravação em andamento
    private long inicioGravacao;
    private final Runnable atualizadorVolume = new Runnable() {
        @Override
        public void run() {
            if (!gravando || gravador == null) return;
            int amplitude = 0;
            try {
                amplitude = gravador.getMaxAmplitude();   // 0 a 32767: o volume do último instante
            } catch (Exception e) {
                // ignora: tenta de novo no próximo ciclo
            }
            // A raiz quadrada deixa a barra mais sensível a sons baixos
            int nivel = (int) (Math.sqrt(amplitude / 32767.0) * 100);
            progressVolume.setProgress(nivel);

            long seg = (SystemClock.elapsedRealtime() - inicioGravacao) / 1000;
            txtAudio.setText(String.format(Locale.US, "Gravando...  %02d:%02d", seg / 60, seg % 60));
            handler.postDelayed(this, 100);   // repete a cada 100 ms = tempo real
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_momento_form);

        dao = new TripLogDAO(this);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        toolbar = findViewById(R.id.toolbar);
        edtTitulo = findViewById(R.id.edtTitulo);
        edtTexto = findViewById(R.id.edtTexto);
        txtDataHora = findViewById(R.id.txtDataHora);
        txtLocalizacao = findViewById(R.id.txtLocalizacao);
        txtAudio = findViewById(R.id.txtAudio);
        imgFoto = findViewById(R.id.imgFoto);
        progressVolume = findViewById(R.id.progressVolume);
        btnSalvar = findViewById(R.id.btnSalvar);
        btnLocalizar = findViewById(R.id.btnLocalizar);
        btnFoto = findViewById(R.id.btnFoto);
        btnGravar = findViewById(R.id.btnGravar);
        btnOuvir = findViewById(R.id.btnOuvir);
        txtClima = findViewById(R.id.txtClima);
        txtDirecaoAgora = findViewById(R.id.txtDirecaoAgora);
        txtGiroscopio = findViewById(R.id.txtGiroscopio);
        txtDirecaoSalva = findViewById(R.id.txtDirecaoSalva);
        progressGiro = findViewById(R.id.progressGiro);
        btnDirecao = findViewById(R.id.btnDirecao);

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        sensorRotacao = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        sensorGiroscopio = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);

        toolbar.setNavigationOnClickListener(v -> finish());

        if (savedInstanceState != null) {
            // A tela foi recriada (ex.: girou o celular): recupera o que estava em andamento
            momento = (MomentoModel) savedInstanceState.getSerializable("momento_estado");
            novo = savedInstanceState.getBoolean("novo");
            fotoOriginal = savedInstanceState.getString("foto_original");
            audioOriginal = savedInstanceState.getString("audio_original");
            fotoPendente = savedInstanceState.getString("foto_pendente");
        } else {
            MomentoModel editando = (MomentoModel) getIntent().getSerializableExtra("momento");
            if (editando != null) {
                momento = editando;
                novo = false;
                edtTitulo.setText(momento.getTitulo());
                edtTexto.setText(momento.getTexto());
            } else {
                momento = new MomentoModel();
                momento.setViagemId(getIntent().getLongExtra("viagem_id", 0));
                momento.setDataHora(System.currentTimeMillis());   // data/hora automática
                novo = true;
            }
            fotoOriginal = momento.getFotoCaminho();
            audioOriginal = momento.getAudioCaminho();
        }
        if (momento.getId() > 0) {
            toolbar.setTitle("Editar momento");
        }

        txtDataHora.setText(Util.formatarDataHora(momento.getDataHora()));

        btnLocalizar.setOnClickListener(v -> pedirPermissao(
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION},
                REQ_LOCALIZACAO,
                "Usar a localização",
                "O TripLog usa o GPS para guardar onde você estava neste momento "
                        + "e mostrar o trajeto da viagem no mapa."));

        btnFoto.setOnClickListener(v -> pedirPermissao(
                new String[]{Manifest.permission.CAMERA},
                REQ_CAMERA,
                "Usar a câmera",
                "A câmera é usada para tirar a foto deste momento da viagem."));

        btnGravar.setOnClickListener(v -> {
            if (gravando) {
                pararGravacao();
            } else {
                pedirPermissao(
                        new String[]{Manifest.permission.RECORD_AUDIO},
                        REQ_MICROFONE,
                        "Usar o microfone",
                        "O microfone é usado para gravar uma nota de voz sobre este momento.");
            }
        });

        btnDirecao.setOnClickListener(v -> registrarDirecao());
        btnOuvir.setOnClickListener(v -> alternarReproducao());
        btnSalvar.setOnClickListener(v -> salvar());

        atualizarDeclinacao();
        atualizarTextoLocal();
        atualizarTextoClima();
        atualizarTextoDirecao();
        mostrarFoto();
        atualizarAudio();
    }

    // =====================================================================
    //  PERMISSÕES EM TEMPO DE EXECUÇÃO
    // =====================================================================

    /** true se pelo menos uma das permissões da lista já foi concedida. */
    private boolean temPermissao(String[] permissoes) {
        for (String p : permissoes) {
            if (ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
        }
        return false;
    }

    /**
     * Fluxo: já tem a permissão? usa o recurso. Não tem? mostra uma EXPLICAÇÃO
     * e só depois abre a janela do sistema pedindo a permissão.
     */
    private void pedirPermissao(final String[] permissoes, final int codigo,
                                String titulo, String explicacao) {
        if (temPermissao(permissoes)) {
            aoPermitir(codigo);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(titulo)
                .setMessage(explicacao)
                .setNegativeButton("Agora não", null)
                .setPositiveButton("Continuar", (dialog, which) ->
                        ActivityCompat.requestPermissions(this, permissoes, codigo))
                .show();
    }

    /** O Android chama este método com a resposta do usuário. */
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        boolean concedida = false;
        for (int r : grantResults) {
            if (r == PackageManager.PERMISSION_GRANTED) concedida = true;
        }

        if (concedida) {
            aoPermitir(requestCode);
        } else if (permissions.length > 0
                && !ActivityCompat.shouldShowRequestPermissionRationale(this, permissions[0])) {
            // Negou com "Não perguntar novamente": só dá para liberar nas configurações
            new AlertDialog.Builder(this)
                    .setTitle("Permissão negada")
                    .setMessage("Para usar este recurso, libere a permissão nas configurações do app.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Abrir configurações", (dialog, which) -> {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", getPackageName(), null));
                        startActivity(intent);
                    })
                    .show();
        } else {
            // Negou normalmente: o app continua funcionando, só sem este recurso
            Toast.makeText(this, "Sem a permissão, este recurso não pode ser usado.",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Executa a ação do recurso depois que a permissão está garantida. */
    private void aoPermitir(int codigo) {
        if (codigo == REQ_LOCALIZACAO) {
            iniciarLocalizacao();
        } else if (codigo == REQ_CAMERA) {
            abrirCamera();
        } else if (codigo == REQ_MICROFONE) {
            iniciarGravacao();
        }
    }

    // =====================================================================
    //  GPS (LocationManager + Geocoder)
    // =====================================================================

    @SuppressLint("MissingPermission")   // a permissão já foi conferida antes de chegar aqui
    private void iniciarLocalizacao() {
        if (buscandoGps) return;

        boolean gpsLigado = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean redeLigada = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        if (!gpsLigado && !redeLigada) {
            new AlertDialog.Builder(this)
                    .setTitle("Localização desligada")
                    .setMessage("Ligue a localização do aparelho para registrar onde você está.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Abrir configurações", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .show();
            return;
        }

        // Se já existe uma posição recente (menos de 2 minutos), usa na hora
        Location recente = null;
        for (String provedor : new String[]{LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER}) {
            try {
                Location l = locationManager.getLastKnownLocation(provedor);
                if (l != null && System.currentTimeMillis() - l.getTime() < 120000
                        && (recente == null || l.getTime() > recente.getTime())) {
                    recente = l;
                }
            } catch (Exception e) {
                // sem permissão para este provedor: ignora
            }
        }
        if (recente != null) {
            aplicarLocalizacao(recente);
            return;
        }

        // Pede atualizações de GPS e de rede; a primeira que chegar vale
        buscandoGps = true;
        boolean iniciou = false;
        for (String provedor : new String[]{LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER}) {
            if (locationManager.isProviderEnabled(provedor)) {
                try {
                    locationManager.requestLocationUpdates(provedor, 0, 0, this,
                            Looper.getMainLooper());
                    iniciou = true;
                } catch (Exception e) {
                    // ex.: só permissão aproximada e provedor GPS: tenta o outro
                }
            }
        }
        if (!iniciou) {
            buscandoGps = false;
            Toast.makeText(this, "Não foi possível acessar a localização.", Toast.LENGTH_LONG).show();
            return;
        }
        txtLocalizacao.setText("Buscando sinal de GPS...");
        btnLocalizar.setEnabled(false);
        handler.postDelayed(timeoutGps, TEMPO_MAX_GPS);
    }

    private void pararLocalizacao() {
        buscandoGps = false;
        handler.removeCallbacks(timeoutGps);
        try {
            locationManager.removeUpdates(this);
        } catch (Exception e) {
            // ignora
        }
        btnLocalizar.setEnabled(true);
    }

    /** Chamado pelo Android quando chega uma posição nova. */
    @Override
    public void onLocationChanged(@NonNull Location location) {
        pararLocalizacao();
        aplicarLocalizacao(location);
    }

    // Estes 3 métodos são exigidos em Androids antigos (antes do 11); não usamos
    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) { }

    @Override
    public void onProviderEnabled(@NonNull String provider) { }

    @Override
    public void onProviderDisabled(@NonNull String provider) { }

    /** Guarda a posição no momento e busca o endereço aproximado em segundo plano. */
    private void aplicarLocalizacao(Location loc) {
        final double lat = loc.getLatitude();
        final double lon = loc.getLongitude();
        momento.setLatitude(lat);
        momento.setLongitude(lon);
        momento.setEndereco(null);
        atualizarDeclinacao();
        atualizarTextoLocal();
        txtLocalizacao.append("\nBuscando endereço...");
        buscarClima(lat, lon);   // com a posição em mãos, busca o clima na internet

        // Geocoder usa a internet e demora: nunca na thread principal (travaria a tela)
        new Thread(() -> {
            String endereco = null;
            try {
                if (Geocoder.isPresent()) {
                    Geocoder geocoder = new Geocoder(MomentoFormActivity.this, new Locale("pt", "BR"));
                    List<Address> lista = geocoder.getFromLocation(lat, lon, 1);
                    if (lista != null && !lista.isEmpty()) {
                        endereco = lista.get(0).getAddressLine(0);
                    }
                }
            } catch (IOException e) {
                // sem internet ou serviço indisponível: segue só com as coordenadas
            }
            final String achado = endereco;
            // Para mexer na tela, voltamos para a thread principal
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                momento.setEndereco(achado);
                atualizarTextoLocal();
            });
        }).start();
    }

    private void atualizarTextoLocal() {
        if (momento.getLatitude() != null && momento.getLongitude() != null) {
            String texto = String.format(Locale.US, "Lat %.5f   Lon %.5f",
                    momento.getLatitude(), momento.getLongitude());
            if (momento.getEndereco() != null) {
                texto = momento.getEndereco() + "\n" + texto;
            }
            txtLocalizacao.setText(texto);
            btnLocalizar.setText("Atualizar localização");
        } else {
            txtLocalizacao.setText("Nenhuma localização registrada.");
            btnLocalizar.setText("Obter localização");
        }
    }

    // =====================================================================
    //  INTERNET: CLIMA (Open-Meteo, sem chave de API)
    // =====================================================================

    private void atualizarTextoClima() {
        if (momento.getClima() != null) {
            txtClima.setText("⛅ " + momento.getClima());
            txtClima.setVisibility(View.VISIBLE);
        } else {
            txtClima.setVisibility(View.GONE);
        }
    }

    /**
     * Busca o clima atual do local na API gratuita Open-Meteo e guarda o texto no momento.
     * A rede roda em uma Thread (nunca na principal). Sem internet: mensagem clara.
     */
    private void buscarClima(final double lat, final double lon) {
        txtClima.setVisibility(View.VISIBLE);
        if (!Util.temInternet(this)) {
            txtClima.setText("⛅ Sem conexão com a internet: o clima não foi buscado. "
                    + "Conecte-se e toque em \"Atualizar localização\".");
            return;
        }
        txtClima.setText("⛅ Buscando o clima...");

        // Unidade escolhida pelo usuário (SharedPreferences): C ou F
        final boolean fahrenheit = "F".equals(Util.getUnidadeTemp(this));
        final String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&current=temperature_2m,weather_code,wind_speed_10m&timezone=auto%s",
                lat, lon, fahrenheit ? "&temperature_unit=fahrenheit" : "");

        new Thread(() -> {
            String resultado = null;
            try {
                String json = Http.get(url);
                JSONObject atual = new JSONObject(json).getJSONObject("current");
                double temperatura = atual.getDouble("temperature_2m");
                int codigo = atual.getInt("weather_code");
                double vento = atual.getDouble("wind_speed_10m");
                resultado = String.format(new Locale("pt", "BR"), "%.1f %s  •  %s  •  vento %.0f km/h",
                        temperatura, fahrenheit ? "°F" : "°C", Util.descricaoClima(codigo), vento);
            } catch (Exception e) {
                // sem sinal, servidor fora do ar ou resposta inesperada
            }
            final String clima = resultado;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (clima != null) {
                    momento.setClima(clima);
                    atualizarTextoClima();
                } else {
                    txtClima.setText("⛅ Não foi possível buscar o clima agora. "
                            + "Verifique a internet e toque em \"Atualizar localização\".");
                }
            });
        }).start();
    }

    // =====================================================================
    //  BÚSSOLA E GIROSCÓPIO (SensorManager)
    // =====================================================================

    /** Calcula a correção entre o norte magnético (sensor) e o verdadeiro, para o local do momento. */
    private void atualizarDeclinacao() {
        if (momento.getLatitude() != null && momento.getLongitude() != null) {
            declinacao = new GeomagneticField(momento.getLatitude().floatValue(),
                    momento.getLongitude().floatValue(), 0f, System.currentTimeMillis())
                    .getDeclination();
        } else {
            declinacao = 0f;   // sem GPS ainda: usa o norte magnético mesmo
        }
    }

    private float azimuteVerdadeiro() {
        return (azimuteMagnetico + declinacao + 360f) % 360f;
    }

    /** Botão "Registrar direção atual": guarda os graus e o ponto cardeal no momento. */
    private void registrarDirecao() {
        if (!temAzimute) {
            Toast.makeText(this, sensorRotacao == null
                            ? "Este aparelho não tem sensor de bússola."
                            : "Aguarde a leitura do sensor e tente de novo.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        float graus = azimuteVerdadeiro();
        momento.setDirecaoGraus(graus);
        momento.setDirecaoCardeal(Util.cardeal(graus));
        atualizarTextoDirecao();
    }

    private void atualizarTextoDirecao() {
        if (momento.getDirecaoGraus() != null) {
            txtDirecaoSalva.setText(String.format(Locale.getDefault(), "Direção registrada: %.0f° (%s)",
                    momento.getDirecaoGraus(), momento.getDirecaoCardeal()));
        } else {
            txtDirecaoSalva.setText("Nenhuma direção registrada.");
        }
    }

    // =====================================================================
    //  CÂMERA (Intent + FileProvider)
    // =====================================================================

    private void abrirCamera() {
        try {
            File pasta = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (pasta == null) pasta = getFilesDir();
            File arquivo = new File(pasta, "FOTO_" + Util.carimbo() + ".jpg");
            fotoPendente = arquivo.getAbsolutePath();

            // O app da câmera é outro app: precisa de um endereço (Uri) autorizado para gravar a foto
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", arquivo);
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            startActivityForResult(intent, REQ_FOTO);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Nenhum app de câmera encontrado.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao abrir a câmera: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FOTO) return;

        if (resultCode == RESULT_OK && fotoPendente != null) {
            // Se já havia uma foto NOVA ainda não salva, apaga (a foto original só é apagada ao salvar)
            String atual = momento.getFotoCaminho();
            if (atual != null && !atual.equals(fotoOriginal)) {
                Util.apagarArquivo(atual);
            }
            momento.setFotoCaminho(fotoPendente);
            mostrarFoto();
        } else {
            Util.apagarArquivo(fotoPendente);   // cancelou: apaga o arquivo vazio
        }
        fotoPendente = null;
    }

    private void mostrarFoto() {
        Bitmap bmp = ImagemUtil.carregar(momento.getFotoCaminho(), 1024);
        if (bmp != null) {
            imgFoto.setImageBitmap(bmp);
            imgFoto.setVisibility(View.VISIBLE);
            btnFoto.setText("Trocar foto");
        } else {
            imgFoto.setVisibility(View.GONE);
            btnFoto.setText("Tirar foto");
        }
    }

    // =====================================================================
    //  MICROFONE (MediaRecorder + MediaPlayer)
    // =====================================================================

    private void iniciarGravacao() {
        pararReproducao();
        File pasta = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (pasta == null) pasta = getFilesDir();
        File arquivo = new File(pasta, "AUDIO_" + Util.carimbo() + ".m4a");

        try {
            // O construtor com Context é o recomendado a partir do Android 12
            gravador = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    ? new MediaRecorder(this) : new MediaRecorder();
            gravador.setAudioSource(MediaRecorder.AudioSource.MIC);
            gravador.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            gravador.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            gravador.setAudioSamplingRate(44100);
            gravador.setAudioEncodingBitRate(96000);
            gravador.setMaxDuration(120000);   // no máximo 2 minutos
            gravador.setOnInfoListener((mr, what, extra) -> {
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    pararGravacao();
                }
            });
            gravador.setOutputFile(arquivo.getAbsolutePath());
            gravador.prepare();
            gravador.start();
        } catch (Exception e) {
            liberarGravador();
            Util.apagarArquivo(arquivo.getAbsolutePath());
            Toast.makeText(this, "Não foi possível gravar: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        audioGravando = arquivo.getAbsolutePath();
        gravando = true;
        inicioGravacao = SystemClock.elapsedRealtime();
        btnGravar.setText("Parar gravação");
        btnGravar.setIconResource(R.drawable.ic_stop);
        btnOuvir.setEnabled(false);
        handler.post(atualizadorVolume);   // começa a atualizar a barra de volume
    }

    private void pararGravacao() {
        if (!gravando) return;
        gravando = false;
        handler.removeCallbacks(atualizadorVolume);

        boolean ok = true;
        try {
            gravador.stop();
        } catch (RuntimeException e) {
            ok = false;   // parou rápido demais: o arquivo não tem áudio válido
        }
        liberarGravador();
        progressVolume.setProgress(0);
        btnGravar.setText("Gravar");
        btnGravar.setIconResource(R.drawable.ic_mic);

        if (ok) {
            String atual = momento.getAudioCaminho();
            if (atual != null && !atual.equals(audioOriginal)) {
                Util.apagarArquivo(atual);   // regravou: descarta a gravação nova anterior
            }
            momento.setAudioCaminho(audioGravando);
        } else {
            Util.apagarArquivo(audioGravando);
            Toast.makeText(this, "Gravação muito curta. Tente de novo.", Toast.LENGTH_SHORT).show();
        }
        audioGravando = null;
        atualizarAudio();
    }

    private void liberarGravador() {
        if (gravador != null) {
            gravador.release();   // libera o microfone para outros apps
            gravador = null;
        }
    }

    private void atualizarAudio() {
        btnOuvir.setEnabled(!gravando && momento.getAudioCaminho() != null);
        if (!gravando) {
            txtAudio.setText(momento.getAudioCaminho() != null
                    ? "Nota de voz gravada." : "Nenhuma nota de voz gravada.");
        }
    }

    /** Botão Ouvir/Parar: toca o áudio gravado com o MediaPlayer. */
    private void alternarReproducao() {
        if (player != null) {
            pararReproducao();
            return;
        }
        String caminho = momento.getAudioCaminho();
        if (caminho == null) return;
        try {
            player = new MediaPlayer();
            player.setDataSource(caminho);
            player.prepare();
            player.setOnCompletionListener(mp -> pararReproducao());   // terminou sozinho
            player.start();
            btnOuvir.setText("Parar");
            btnOuvir.setIconResource(R.drawable.ic_stop);
        } catch (Exception e) {
            pararReproducao();
            Toast.makeText(this, "Não foi possível tocar o áudio.", Toast.LENGTH_SHORT).show();
        }
    }

    private void pararReproducao() {
        if (player != null) {
            player.release();
            player = null;
        }
        btnOuvir.setText("Ouvir");
        btnOuvir.setIconResource(R.drawable.ic_play);
    }

    // =====================================================================
    //  SALVAR / CICLO DE VIDA
    // =====================================================================

    private void salvar() {
        if (gravando) pararGravacao();   // garante que o arquivo de áudio foi finalizado

        String titulo = edtTitulo.getText().toString().trim();
        String texto = edtTexto.getText().toString().trim();

        if (titulo.isEmpty()) {
            edtTitulo.setError("Dê um título ao momento");
            edtTitulo.requestFocus();
            return;
        }
        momento.setTitulo(titulo);
        momento.setTexto(texto);

        boolean ok;
        if (novo) {
            long id = dao.salvarMomento(momento);   // devolve o id gerado (>0 = deu certo)
            ok = id > 0;
            if (ok) {
                momento.setId(id);
                novo = false;
            }
        } else {
            ok = dao.alterarMomento(momento);
        }

        if (ok) {
            // Se trocou a foto/áudio, agora é seguro apagar os arquivos antigos
            if (fotoOriginal != null && !fotoOriginal.equals(momento.getFotoCaminho())) {
                Util.apagarArquivo(fotoOriginal);
            }
            if (audioOriginal != null && !audioOriginal.equals(momento.getAudioCaminho())) {
                Util.apagarArquivo(audioOriginal);
            }
            salvou = true;
            Toast.makeText(this, "Momento salvo!", Toast.LENGTH_SHORT).show();
            finish();
        } else {
            Toast.makeText(this, "Erro ao salvar: " + dao.msmErro, Toast.LENGTH_LONG).show();
        }
    }

    /** Ao voltar para a tela, liga os sensores de direção. */
    @Override
    protected void onResume() {
        super.onResume();
        if (sensorRotacao != null) {
            sensorManager.registerListener(ouvinteSensores, sensorRotacao, SensorManager.SENSOR_DELAY_UI);
        } else {
            txtDirecaoAgora.setText("Este aparelho não tem sensor de bússola.");
        }
        if (sensorGiroscopio != null) {
            sensorManager.registerListener(ouvinteSensores, sensorGiroscopio, SensorManager.SENSOR_DELAY_UI);
        } else {
            txtGiroscopio.setText("Giroscópio indisponível neste aparelho.");
        }
    }

    /** Ao sair da tela, para tudo o que usa hardware (GPS, sensores, microfone, alto-falante). */
    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(ouvinteSensores);
        pararLocalizacao();
        pararGravacao();
        pararReproducao();
    }

    /** Guarda o estado para sobreviver à rotação da tela. */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putSerializable("momento_estado", momento);
        outState.putBoolean("novo", novo);
        outState.putString("foto_original", fotoOriginal);
        outState.putString("audio_original", audioOriginal);
        outState.putString("foto_pendente", fotoPendente);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Saiu sem salvar: apaga a foto/áudio novos para não deixar arquivo órfão
        if (isFinishing() && !salvou) {
            String foto = momento.getFotoCaminho();
            if (foto != null && !foto.equals(fotoOriginal)) Util.apagarArquivo(foto);
            String audio = momento.getAudioCaminho();
            if (audio != null && !audio.equals(audioOriginal)) Util.apagarArquivo(audio);
        }
    }
}
