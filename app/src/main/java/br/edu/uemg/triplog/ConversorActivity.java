package br.edu.uemg.triplog;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Calculadora de câmbio e gastos da viagem.
 * Busca a cotação (moeda -> real) na AwesomeAPI com HttpURLConnection em uma Thread,
 * converte o valor digitado e soma ao total da viagem (guardado em SharedPreferences).
 */
public class ConversorActivity extends AppCompatActivity {

    private static final String[] CODIGOS = {"USD", "EUR", "GBP", "ARS", "CLP", "JPY"};
    private static final String[] NOMES = {
            "USD - Dólar americano", "EUR - Euro", "GBP - Libra esterlina",
            "ARS - Peso argentino", "CLP - Peso chileno", "JPY - Iene japonês"};

    private final NumberFormat formatoReal = NumberFormat.getCurrencyInstance(new Locale("pt", "BR"));

    private Spinner spnMoeda;
    private TextView txtCotacao, txtResultado, txtTotal;
    private TextInputEditText edtValor;
    private MaterialButton btnAtualizar, btnSomar, btnZerar;

    private long viagemId;
    private double cotacao = 0;          // quantos reais vale 1 unidade da moeda (0 = ainda sem cotação)

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_conversor);

        viagemId = getIntent().getLongExtra("viagem_id", 0);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        spnMoeda = findViewById(R.id.spnMoeda);
        txtCotacao = findViewById(R.id.txtCotacao);
        txtResultado = findViewById(R.id.txtResultado);
        txtTotal = findViewById(R.id.txtTotal);
        edtValor = findViewById(R.id.edtValor);
        btnAtualizar = findViewById(R.id.btnAtualizar);
        btnSomar = findViewById(R.id.btnSomar);
        btnZerar = findViewById(R.id.btnZerar);

        toolbar.setNavigationOnClickListener(v -> finish());

        spnMoeda.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, NOMES));
        // Ao escolher outra moeda, busca a cotação dela
        spnMoeda.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                buscarCotacao();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        btnAtualizar.setOnClickListener(v -> buscarCotacao());

        // A cada número digitado, recalcula a conversão
        edtValor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                atualizarResultado();
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });

        btnSomar.setOnClickListener(v -> somarAoTotal());
        btnZerar.setOnClickListener(v -> {
            Util.setGastoCentavos(this, viagemId, 0);
            atualizarTotal();
        });

        atualizarTotal();
    }

    /** Busca a cotação da moeda escolhida (ex.: USD-BRL). Sem internet: mensagem clara. */
    private void buscarCotacao() {
        cotacao = 0;
        atualizarResultado();
        final String moeda = CODIGOS[spnMoeda.getSelectedItemPosition()];

        if (!Util.temInternet(this)) {
            txtCotacao.setText("Sem conexão com a internet. Conecte-se e toque em \"Atualizar cotação\".");
            return;
        }
        txtCotacao.setText("Buscando cotação...");

        new Thread(() -> {
            double valor = 0;
            String quando = "";
            try {
                String json = Http.get("https://economia.awesomeapi.com.br/json/last/" + moeda + "-BRL");
                // A resposta vem assim: {"USDBRL":{"bid":"5.43", "create_date":"2026-12-05 10:32:11", ...}}
                JSONObject par = new JSONObject(json).getJSONObject(moeda + "BRL");
                valor = Double.parseDouble(par.getString("bid"));
                quando = par.optString("create_date", "");
            } catch (Exception e) {
                valor = 0;
            }
            final double cotacaoFinal = valor;
            final String quandoFinal = quando;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                // Se o usuário trocou de moeda enquanto buscava, ignora esta resposta antiga
                if (!moeda.equals(CODIGOS[spnMoeda.getSelectedItemPosition()])) return;
                if (cotacaoFinal > 0) {
                    cotacao = cotacaoFinal;
                    String hora = quandoFinal.length() >= 16 ? "  (atualizado " + quandoFinal.substring(11, 16) + ")" : "";
                    txtCotacao.setText(String.format(new Locale("pt", "BR"),
                            "1 %s = %s%s", moeda, formatoReal.format(cotacao), hora));
                    atualizarResultado();
                } else {
                    txtCotacao.setText("Não foi possível obter a cotação agora. Verifique a internet e tente de novo.");
                }
            });
        }).start();
    }

    /** Lê o valor digitado (aceita vírgula ou ponto). Devolve -1 se estiver vazio/inválido. */
    private double lerValor() {
        String texto = edtValor.getText().toString().trim().replace(',', '.');
        if (texto.isEmpty()) return -1;
        try {
            return Double.parseDouble(texto);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void atualizarResultado() {
        double valor = lerValor();
        if (valor < 0) {
            txtResultado.setText("Digite um valor para ver em reais.");
        } else if (cotacao <= 0) {
            txtResultado.setText("Aguardando a cotação...");
        } else {
            txtResultado.setText("= " + formatoReal.format(valor * cotacao));
        }
    }

    private void somarAoTotal() {
        double valor = lerValor();
        if (valor <= 0) {
            Toast.makeText(this, "Digite um valor maior que zero.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (cotacao <= 0) {
            Toast.makeText(this, "Ainda não há cotação. Verifique a internet.", Toast.LENGTH_SHORT).show();
            return;
        }
        long centavos = Math.round(valor * cotacao * 100);
        Util.setGastoCentavos(this, viagemId, Util.getGastoCentavos(this, viagemId) + centavos);
        edtValor.setText("");
        atualizarTotal();
        Toast.makeText(this, "Somado ao total!", Toast.LENGTH_SHORT).show();
    }

    private void atualizarTotal() {
        long centavos = Util.getGastoCentavos(this, viagemId);
        txtTotal.setText(formatoReal.format(centavos / 100.0));
    }
}
