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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.List;

import br.edu.uemg.triplog.Adapter.MomentoAdapter;
import br.edu.uemg.triplog.DAO.TripLogDAO;
import br.edu.uemg.triplog.Model.MomentoModel;
import br.edu.uemg.triplog.Model.ViagemModel;

/**
 * Lista os momentos de UMA viagem (a viagem chega pela Intent).
 *  - Toque curto  -> detalhes do momento
 *  - Toque longo  -> Editar / Excluir
 *  - Botão (+)    -> novo momento
 */
public class MomentosActivity extends AppCompatActivity {

    private static final int MENU_EDITAR = 1;
    private static final int MENU_EXCLUIR = 2;

    private ListView listaMomentos;
    private EditText edtBusca;
    private TextView txtVazio;
    private FloatingActionButton fabNovo;
    private MaterialToolbar toolbar;
    private TextView txtResumo;
    private MaterialButton btnMapa;

    private TripLogDAO dao;
    private MomentoAdapter adapter;
    private ViagemModel viagem;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_momentos);

        dao = new TripLogDAO(this);
        viagem = (ViagemModel) getIntent().getSerializableExtra("viagem");
        if (viagem == null) {          // segurança: sem viagem não há o que mostrar
            finish();
            return;
        }

        toolbar = findViewById(R.id.toolbar);
        listaMomentos = findViewById(R.id.listaMomentos);
        edtBusca = findViewById(R.id.edtBusca);
        txtVazio = findViewById(R.id.txtVazio);
        fabNovo = findViewById(R.id.fabNovo);
        txtResumo = findViewById(R.id.txtResumo);
        btnMapa = findViewById(R.id.btnMapa);

        toolbar.setTitle(viagem.getNome());
        toolbar.setSubtitle(viagem.getDestino() + "  •  "
                + Util.formatarPeriodo(viagem.getDataInicio(), viagem.getDataFim()));
        toolbar.setNavigationOnClickListener(v -> finish());

        listaMomentos.setEmptyView(txtVazio);
        registerForContextMenu(listaMomentos);

        // Toque curto: abre os detalhes (enviamos só o id; a tela de detalhes busca no banco)
        listaMomentos.setOnItemClickListener((parent, view, position, id) -> {
            MomentoModel m = adapter.getItem(position);
            Intent intent = new Intent(MomentosActivity.this, DetalhesMomentoActivity.class);
            intent.putExtra("momento_id", m.getId());
            startActivity(intent);
        });

        // Botão "Ver mapa": abre o mapa com o trajeto da viagem
        btnMapa.setOnClickListener(v -> {
            Intent intent = new Intent(MomentosActivity.this, MapaActivity.class);
            intent.putExtra("viagem", viagem);
            startActivity(intent);
        });

        fabNovo.setOnClickListener(v -> {
            Intent intent = new Intent(MomentosActivity.this, MomentoFormActivity.class);
            intent.putExtra("viagem_id", viagem.getId());
            startActivity(intent);
        });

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

    @Override
    protected void onResume() {
        super.onResume();
        if (viagem != null) {
            carregarLista();
        }
    }

    private void carregarLista() {
        String filtro = edtBusca.getText().toString().trim();
        List<MomentoModel> momentos = dao.listarMomentos(viagem.getId(), filtro);
        adapter = new MomentoAdapter(this, momentos);
        listaMomentos.setAdapter(adapter);
        atualizarResumo();
    }

    /** Faixa azul: total de momentos, quantos têm GPS e a distância percorrida entre eles. */
    private void atualizarResumo() {
        List<MomentoModel> todos = dao.listarMomentos(viagem.getId(), "");   // sem filtro
        int comGps = 0;
        for (MomentoModel m : todos) {
            if (m.getLatitude() != null) comGps++;
        }
        String resumo = todos.size() + (todos.size() == 1 ? " momento" : " momentos");
        if (comGps >= 2) {
            resumo += "  •  " + Util.formatarDistancia(Util.distanciaTotalMetros(todos)) + " percorridos";
        } else {
            resumo += "  •  " + comGps + " com GPS";
        }
        txtResumo.setText(resumo);
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v, ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        menu.setHeaderTitle("Momento");
        menu.add(Menu.NONE, MENU_EDITAR, 0, "Editar momento");
        menu.add(Menu.NONE, MENU_EXCLUIR, 1, "Excluir momento");
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        AdapterView.AdapterContextMenuInfo info =
                (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        final MomentoModel momento = adapter.getItem(info.position);

        if (item.getItemId() == MENU_EDITAR) {
            Intent intent = new Intent(this, MomentoFormActivity.class);
            intent.putExtra("viagem_id", viagem.getId());
            intent.putExtra("momento", momento);   // com extra "momento" = modo edição
            startActivity(intent);
            return true;
        }
        if (item.getItemId() == MENU_EXCLUIR) {
            new AlertDialog.Builder(this)
                    .setTitle("Excluir momento")
                    .setMessage("Excluir \"" + momento.getTitulo() + "\"?")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Excluir", (dialog, which) -> {
                        if (dao.excluirMomento(momento)) {
                            Toast.makeText(this, "Momento excluído", Toast.LENGTH_SHORT).show();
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
