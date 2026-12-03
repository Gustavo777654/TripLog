package br.edu.uemg.triplog.Model;

import java.io.Serializable;

/**
 * Model (entidade) de um momento da viagem.
 * Os campos de GPS, foto, áudio, direção e clima já existem aqui e no banco,
 * mas só serão preenchidos nas próximas etapas (GPS, câmera, microfone, bússola, internet).
 * Campos opcionais usam Double/Float (objetos) para poderem ser null = "não registrado".
 */
public class MomentoModel implements Serializable {

    private long id;                 // 0 = momento ainda não salvo
    private long viagemId;           // a qual viagem este momento pertence
    private String titulo;
    private String texto;
    private long dataHora;           // data/hora automática (milissegundos)

    // --- GPS (etapa 3) ---
    private Double latitude;
    private Double longitude;
    private String endereco;

    // --- Câmera (etapa 4) e Microfone (etapa 5): guardamos só o caminho do arquivo ---
    private String fotoCaminho;
    private String audioCaminho;

    // --- Bússola / giroscópio (etapa 6) ---
    private Float direcaoGraus;
    private String direcaoCardeal;

    // --- Internet: clima (etapa 7) ---
    private String clima;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public long getViagemId() { return viagemId; }
    public void setViagemId(long viagemId) { this.viagemId = viagemId; }

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }

    public long getDataHora() { return dataHora; }
    public void setDataHora(long dataHora) { this.dataHora = dataHora; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }

    public String getEndereco() { return endereco; }
    public void setEndereco(String endereco) { this.endereco = endereco; }

    public String getFotoCaminho() { return fotoCaminho; }
    public void setFotoCaminho(String fotoCaminho) { this.fotoCaminho = fotoCaminho; }

    public String getAudioCaminho() { return audioCaminho; }
    public void setAudioCaminho(String audioCaminho) { this.audioCaminho = audioCaminho; }

    public Float getDirecaoGraus() { return direcaoGraus; }
    public void setDirecaoGraus(Float direcaoGraus) { this.direcaoGraus = direcaoGraus; }

    public String getDirecaoCardeal() { return direcaoCardeal; }
    public void setDirecaoCardeal(String direcaoCardeal) { this.direcaoCardeal = direcaoCardeal; }

    public String getClima() { return clima; }
    public void setClima(String clima) { this.clima = clima; }
}
