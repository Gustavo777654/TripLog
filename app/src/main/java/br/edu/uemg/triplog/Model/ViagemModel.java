package br.edu.uemg.triplog.Model;

import java.io.Serializable;

/**
 * Model (entidade) de uma viagem.
 * É Serializable para podermos enviar o objeto de uma tela para outra
 * usando Intent.putExtra (mesma técnica usada no AppCadProdutos da aula).
 */
public class ViagemModel implements Serializable {

    private long id;            // 0 = viagem ainda não salva no banco
    private String nome;
    private String destino;
    private long dataInicio;    // data guardada em milissegundos
    private long dataFim;
    private int qtdMomentos;    // não é coluna do banco: é calculado na consulta (para mostrar na lista)

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }

    public String getDestino() { return destino; }
    public void setDestino(String destino) { this.destino = destino; }

    public long getDataInicio() { return dataInicio; }
    public void setDataInicio(long dataInicio) { this.dataInicio = dataInicio; }

    public long getDataFim() { return dataFim; }
    public void setDataFim(long dataFim) { this.dataFim = dataFim; }

    public int getQtdMomentos() { return qtdMomentos; }
    public void setQtdMomentos(int qtdMomentos) { this.qtdMomentos = qtdMomentos; }
}
