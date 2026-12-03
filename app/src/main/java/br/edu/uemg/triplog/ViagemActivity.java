package br.edu.uemg.triplog;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Calendar;

import br.edu.uemg.triplog.DAO.TripLogDAO;
import br.edu.uemg.triplog.Model.ViagemModel;

/**
 * Formulário de viagem. Serve para DUAS coisas:
 *  - criar: a tela abre sem extra "viagem"
 *  - editar: a tela abre com o extra "viagem" e já vem preenchida
 */
public class ViagemActivity extends AppCompatActivity {

    private TextInputEditText edtNome, edtDestino, edtInicio, edtFim;
    private MaterialButton btnSalvar;
    private MaterialToolbar toolbar;

    private TripLogDAO dao;
    private ViagemModel viagem;          // null = nova viagem
    private long dataInicio = 0;         // datas em milissegundos (0 = ainda não escolhida)
    private long dataFim = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_viagem);

        dao = new TripLogDAO(this);

        toolbar = findViewById(R.id.toolbar);
        edtNome = findViewById(R.id.edtNome);
        edtDestino = findViewById(R.id.edtDestino);
        edtInicio = findViewById(R.id.edtInicio);
        edtFim = findViewById(R.id.edtFim);
        btnSalvar = findViewById(R.id.btnSalvar);

        // Seta de voltar da barra azul
        toolbar.setNavigationOnClickListener(v -> finish());

        // Se veio uma viagem pela Intent, estamos editando: preenche os campos
        viagem = (ViagemModel) getIntent().getSerializableExtra("viagem");
        if (viagem != null) {
            toolbar.setTitle("Editar viagem");
            edtNome.setText(viagem.getNome());
            edtDestino.setText(viagem.getDestino());
            dataInicio = viagem.getDataInicio();
            dataFim = viagem.getDataFim();
            edtInicio.setText(Util.formatarData(dataInicio));
            edtFim.setText(Util.formatarData(dataFim));
        }

        edtInicio.setOnClickListener(v -> escolherData(true));
        edtFim.setOnClickListener(v -> escolherData(false));
        btnSalvar.setOnClickListener(v -> salvar());
    }

    /** Abre o calendário. "inicio" = true escolhe a data de início, false a data de fim. */
    private void escolherData(final boolean inicio) {
        Calendar c = Calendar.getInstance();
        long atual = inicio ? dataInicio : dataFim;
        if (atual > 0) {
            c.setTimeInMillis(atual);   // abre já na data escolhida antes
        }
        new DatePickerDialog(this, (view, ano, mes, dia) -> {
            Calendar escolhida = Calendar.getInstance();
            escolhida.set(ano, mes, dia, 0, 0, 0);
            escolhida.set(Calendar.MILLISECOND, 0);
            if (inicio) {
                dataInicio = escolhida.getTimeInMillis();
                edtInicio.setText(Util.formatarData(dataInicio));
            } else {
                dataFim = escolhida.getTimeInMillis();
                edtFim.setText(Util.formatarData(dataFim));
            }
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void salvar() {
        String nome = edtNome.getText().toString().trim();
        String destino = edtDestino.getText().toString().trim();

        // Validações: mostram erro no próprio campo
        if (nome.isEmpty()) {
            edtNome.setError("Informe o nome da viagem");
            edtNome.requestFocus();
            return;
        }
        if (destino.isEmpty()) {
            edtDestino.setError("Informe o destino");
            edtDestino.requestFocus();
            return;
        }
        if (dataInicio == 0 || dataFim == 0) {
            Toast.makeText(this, "Escolha as datas de início e fim", Toast.LENGTH_SHORT).show();
            return;
        }
        if (dataFim < dataInicio) {
            Toast.makeText(this, "A data de fim não pode ser antes do início", Toast.LENGTH_SHORT).show();
            return;
        }

        boolean novo = (viagem == null);
        if (novo) {
            viagem = new ViagemModel();
        }
        viagem.setNome(nome);
        viagem.setDestino(destino);
        viagem.setDataInicio(dataInicio);
        viagem.setDataFim(dataFim);

        boolean ok = novo ? dao.salvarViagem(viagem) : dao.alterarViagem(viagem);
        if (ok) {
            Toast.makeText(this, "Viagem salva!", Toast.LENGTH_SHORT).show();
            finish();   // volta para a lista (que recarrega no onResume)
        } else {
            Toast.makeText(this, "Erro ao salvar: " + dao.msmErro, Toast.LENGTH_LONG).show();
        }
    }
}
