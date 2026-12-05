package br.edu.uemg.triplog;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ContextMenu;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.List;

import br.edu.uemg.triplog.Adapter.ViagemAdapter;
import br.edu.uemg.triplog.DAO.TripLogDAO;
import br.edu.uemg.triplog.Model.ViagemModel;

/**
 * Tela inicial: lista de viagens (ListView) com busca.
 *  - Toque curto em uma viagem  -> abre os momentos dela
 *  - Toque longo                -> menu de contexto (Editar / Excluir)
 *  - Botão laranja (+)          -> cria uma nova viagem
 */
public class MainActivity extends AppCompatActivity {

    private static final int MENU_EDITAR = 1;
    private static final int MENU_EXCLUIR = 2;

    private ListView listaViagens;
    private EditText edtBusca;
    private TextView txtVazio;
    private FloatingActionButton fabNova;

    private TripLogDAO dao;
    private ViagemAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dao = new TripLogDAO(this);

        // Menu da barra azul: escolher a unidade de temperatura (SharedPreferences)
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.inflateMenu(R.menu.menu_main);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_unidade) {
                escolherUnidadeTemperatura();
                return true;
            }
            return false;
        });

        // Liga os componentes do XML às variáveis Java
        listaViagens = findViewById(R.id.listaViagens);
        edtBusca = findViewById(R.id.edtBusca);
        txtVazio = findViewById(R.id.txtVazio);
        fabNova = findViewById(R.id.fabNova);

        // Texto mostrado quando a lista está vazia
        listaViagens.setEmptyView(txtVazio);
        // Registra a lista para ter menu de contexto (toque longo)
        registerForContextMenu(listaViagens);

        // Toque curto: abre os momentos da viagem, enviando o objeto pela Intent
        listaViagens.setOnItemClickListener((parent, view, position, id) -> {
            ViagemModel viagem = adapter.getItem(position);
            Intent intent = new Intent(MainActivity.this, MomentosActivity.class);
            intent.putExtra("viagem", viagem);
            startActivity(intent);
        });

        // Botão (+): abre o formulário vazio
        fabNova.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ViagemActivity.class)));

        // Busca: a cada letra digitada, recarrega a lista filtrada
        edtBusca.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                carregarLista();
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });
    }

    /** Janela para escolher °C ou °F; a escolha fica salva em SharedPreferences. */
    private void escolherUnidadeTemperatura() {
        String[] opcoes = {"Celsius (°C)", "Fahrenheit (°F)"};
        int marcada = "F".equals(Util.getUnidadeTemp(this)) ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle("Unidade de temperatura")
                .setSingleChoiceItems(opcoes, marcada, (dialog, which) -> {
                    Util.setUnidadeTemp(this, which == 1 ? "F" : "C");
                    Toast.makeText(this, "Unidade salva: " + opcoes[which], Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    /** onResume roda sempre que a tela volta ao topo (ex.: depois de salvar uma viagem). */
    @Override
    protected void onResume() {
        super.onResume();
        carregarLista();
    }

    private void carregarLista() {
        String filtro = edtBusca.getText().toString().trim();
        List<ViagemModel> viagens = dao.listarViagens(filtro);
        adapter = new ViagemAdapter(this, viagens);
        listaViagens.setAdapter(adapter);
    }

    // ---------------- Menu de contexto (toque longo) ----------------

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v, ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        menu.setHeaderTitle("Viagem");
        menu.add(Menu.NONE, MENU_EDITAR, 0, "Editar viagem");
        menu.add(Menu.NONE, MENU_EXCLUIR, 1, "Excluir viagem");
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        AdapterView.AdapterContextMenuInfo info =
                (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        final ViagemModel viagem = adapter.getItem(info.position);

        if (item.getItemId() == MENU_EDITAR) {
            Intent intent = new Intent(this, ViagemActivity.class);
            intent.putExtra("viagem", viagem);   // com extra = modo edição
            startActivity(intent);
            return true;
        }
        if (item.getItemId() == MENU_EXCLUIR) {
            new AlertDialog.Builder(this)
                    .setTitle("Excluir viagem")
                    .setMessage("Excluir \"" + viagem.getNome() + "\" e todos os momentos dela?")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Excluir", (dialog, which) -> {
                        if (dao.excluirViagem(viagem)) {
                            Toast.makeText(this, "Viagem excluída", Toast.LENGTH_SHORT).show();
                            carregarLista();
                        } else {
                            Toast.makeText(this, "Erro: " + dao.msmErro, Toast.LENGTH_LONG).show();
                        }
                    })
                    .show();
            return true;
        }
        return super.onContextItemSelected(item);
    }
}
