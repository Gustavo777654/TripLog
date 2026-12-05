package br.edu.uemg.triplog;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.GeomagneticField;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.widget.ProgressBar;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import java.util.Locale;

public class BussolaActivity extends AppCompatActivity implements SensorEventListener, LocationListener {

    private ImageView imgSeta;
    private TextView txtDestino;
    private TextView txtDistancia;
    private TextView txtAzimute;
    private TextView txtStatusSensor;
    private TextView txtGiroscopio;
    private ProgressBar progressGiro;

    private SensorManager sensorManager;
    private Sensor gyroscopeSensor;     // giroscópio de verdade (velocidade de giro)
    private Sensor rotationSensor;
    private Sensor accelerometerSensor;
    private Sensor magnetometerSensor;

    private final float[] gravity = new float[3];
    private final float[] geomagnetic = new float[3];
    private boolean hasGravity = false;
    private boolean hasGeomagnetic = false;

    private LocationManager locationManager;
    private Location localDestino;
    private Location localAtual;

    // O sensor aponta para o norte MAGNÉTICO; o GPS calcula direções pelo norte VERDADEIRO.
    // A diferença (declinação) é de cerca de -22° em Minas Gerais e precisa ser corrigida.
    private float declinacao = 0f;

    private float azimuteSuavizado = 0f;
    private boolean primeiroLeitura = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bussola);

        ImageButton btnVoltar = findViewById(R.id.btnVoltarBussola);
        imgSeta = findViewById(R.id.imgSetaBussola);
        txtDestino = findViewById(R.id.txtDestinoBussola);
        txtDistancia = findViewById(R.id.txtDistanciaBussola);
        txtAzimute = findViewById(R.id.txtAzimuteBussola);
        txtStatusSensor = findViewById(R.id.txtStatusSensor);
        txtGiroscopio = findViewById(R.id.txtGiroscopio);
        progressGiro = findViewById(R.id.progressGiro);

        btnVoltar.setOnClickListener(v -> finish());

        double lat = getIntent().getDoubleExtra("latitude", 0.0);
        double lon = getIntent().getDoubleExtra("longitude", 0.0);
        String titulo = getIntent().getStringExtra("titulo");

        if (titulo == null || titulo.trim().isEmpty()) {
            titulo = "Momento registrado";
        }
        txtDestino.setText(titulo);

        if (lat == 0.0 && lon == 0.0) {
            Toast.makeText(this, "Este momento não possui coordenadas GPS salvas.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        localDestino = new Location("destino");
        localDestino.setLatitude(lat);
        localDestino.setLongitude(lon);

        // Declinação magnética do local (varia pouco, então calculamos uma vez só)
        declinacao = new GeomagneticField((float) lat, (float) lon, 0f,
                System.currentTimeMillis()).getDeclination();

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            gyroscopeSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rotationSensor == null) {
                accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                magnetometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            }
        }

        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        iniciarSensores();
        iniciarGps();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        if (locationManager != null) {
            locationManager.removeUpdates(this);
        }
    }

    private void iniciarSensores() {
        if (sensorManager == null) {
            txtStatusSensor.setText("SensorManager indisponível neste aparelho.");
            return;
        }

        // Giroscópio: mede o quanto o celular está girando (°/s) - mostrado na barra laranja
        if (gyroscopeSensor != null) {
            sensorManager.registerListener(this, gyroscopeSensor, SensorManager.SENSOR_DELAY_UI);
        } else {
            txtGiroscopio.setText("Giroscópio indisponível neste aparelho.");
        }

        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
            txtStatusSensor.setText("Bússola: sensor de rotação (funde giroscópio, acelerômetro e magnetômetro)");
        } else if (accelerometerSensor != null && magnetometerSensor != null) {
            sensorManager.registerListener(this, accelerometerSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magnetometerSensor, SensorManager.SENSOR_DELAY_UI);
            txtStatusSensor.setText("Sensor ativo: Acelerômetro + Magnetômetro");
        } else {
            txtStatusSensor.setText("Este dispositivo não possui sensor de bússola/giroscópio.");
        }
    }

    private void iniciarGps() {
        if (locationManager == null) return;

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            txtDistancia.setText("Permissão de GPS não concedida");
            return;
        }

        try {
            // Usa a última localização conhecida apenas se tiver menos de 2 minutos
            Location ultimaGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (ultimaGps != null && (System.currentTimeMillis() - ultimaGps.getTime()) < 120_000) {
                atualizarLocalAtual(ultimaGps);
            }

            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 1, this);
            }
        } catch (SecurityException e) {
            // Usuário liberou só a localização APROXIMADA: o GPS exige a precisa. Segue pela rede.
        }
        try {
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000, 5, this);
            }
        } catch (SecurityException e) {
            txtDistancia.setText("Sem permissão de localização");
        }
    }

    private void atualizarLocalAtual(Location location) {
        // Se já temos uma posição precisa do satélite (<= 25m), ignora leituras imprecisas de antena/Wi-Fi
        if (this.localAtual != null
                && LocationManager.GPS_PROVIDER.equals(this.localAtual.getProvider())
                && !LocationManager.GPS_PROVIDER.equals(location.getProvider())
                && location.getAccuracy() > 30f) {
            return;
        }

        this.localAtual = location;
        float distanciaMetros = location.distanceTo(localDestino);
        if (distanciaMetros >= 1000f) {
            txtDistancia.setText(String.format(Locale.getDefault(), "Distância: %.2f km (±%.0fm)",
                    distanciaMetros / 1000f, location.getAccuracy()));
        } else {
            txtDistancia.setText(String.format(Locale.getDefault(), "Distância: %.0f metros (±%.0fm)",
                    distanciaMetros, location.getAccuracy()));
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        // Giroscópio: velocidade angular nos 3 eixos, em radianos por segundo
        if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            float x = event.values[0], y = event.values[1], z = event.values[2];
            float grausPorSegundo = (float) Math.toDegrees(Math.sqrt(x * x + y * y + z * z));
            txtGiroscopio.setText(String.format(Locale.getDefault(),
                    "Giroscópio (giro do celular): %.0f °/s", grausPorSegundo));
            progressGiro.setProgress(Math.min(100, (int) (grausPorSegundo / 2f)));  // 200 °/s = barra cheia
            return;
        }

        float azimuteBruto = -1f;

        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] rotationMatrix = new float[9];
            float[] orientation = new float[3];
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
            SensorManager.getOrientation(rotationMatrix, orientation);
            azimuteBruto = (float) Math.toDegrees(orientation[0]);
            azimuteBruto = (azimuteBruto + 360f) % 360f;
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, gravity, 0, 3);
            hasGravity = true;
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, geomagnetic, 0, 3);
            hasGeomagnetic = true;
        }

        if (azimuteBruto < 0 && hasGravity && hasGeomagnetic) {
            float[] R = new float[9];
            float[] I = new float[9];
            if (SensorManager.getRotationMatrix(R, I, gravity, geomagnetic)) {
                float[] orientation = new float[3];
                SensorManager.getOrientation(R, orientation);
                azimuteBruto = (float) Math.toDegrees(orientation[0]);
                azimuteBruto = (azimuteBruto + 360f) % 360f;
            }
        }

        if (azimuteBruto >= 0) {
            atualizarInterfaceBussola(azimuteBruto);
        }
    }

    private void atualizarInterfaceBussola(float novoAzimute) {
        if (primeiroLeitura) {
            azimuteSuavizado = novoAzimute;
            primeiroLeitura = false;
        } else {
            float diff = novoAzimute - azimuteSuavizado;
            if (diff > 180f) diff -= 360f;
            if (diff < -180f) diff += 360f;
            azimuteSuavizado = (azimuteSuavizado + 0.2f * diff + 360f) % 360f;
        }

        // Azimute em relação ao norte VERDADEIRO = magnético + declinação
        float azimuteVerdadeiro = (azimuteSuavizado + declinacao + 360f) % 360f;
        String pontoCardeal = obterPontoCardeal(azimuteVerdadeiro);
        txtAzimute.setText(String.format(Locale.getDefault(), "Bússola: %.0f° (%s)", azimuteVerdadeiro, pontoCardeal));

        float rotacaoSeta;
        if (localAtual != null) {
            float bearing = localAtual.bearingTo(localDestino);
            bearing = (bearing + 360f) % 360f;
            rotacaoSeta = (bearing - azimuteVerdadeiro + 360f) % 360f;
        } else {
            rotacaoSeta = (360f - azimuteVerdadeiro) % 360f;
        }

        imgSeta.setRotation(rotacaoSeta);
    }

    private String obterPontoCardeal(float graus) {
        return Util.cardeal(graus);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Não utilizado
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        atualizarLocalAtual(location);
    }

    // Em Androids anteriores ao 11, estes 3 métodos PRECISAM existir, senão o app fecha
    // (AbstractMethodError) quando o GPS é ligado/desligado.
    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) { }

    @Override
    public void onProviderEnabled(@NonNull String provider) { }

    @Override
    public void onProviderDisabled(@NonNull String provider) { }
}
