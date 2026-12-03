package br.edu.uemg.triplog.DAO;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

import br.edu.uemg.triplog.Model.MomentoModel;
import br.edu.uemg.triplog.Model.ViagemModel;
import br.edu.uemg.triplog.Util;

/**
 * DAO (acesso ao banco SQLite) do TripLog.
 * Segue o mesmo padrão do ProdutosDAO da aula: estende SQLiteOpenHelper e
 * usa ContentValues para gravar e Cursor para ler.
 * Aqui ficam as DUAS tabelas: viagens e momentos (1 viagem tem N momentos).
 */
public class TripLogDAO extends SQLiteOpenHelper {

    private static final String DATABASE = "triplog";
    private static final int VERSION = 1;

    public String msmErro = ""; // guarda a mensagem do último erro (para mostrar em Toast)

    public TripLogDAO(Context context) {
        super(context, DATABASE, null, VERSION);
        msmErro = "";
    }

    /** Liga as chaves estrangeiras: ao excluir uma viagem, os momentos dela são excluídos juntos. */
    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    /** Executado só na primeira vez, quando o banco ainda não existe. */
    @Override
    public void onCreate(SQLiteDatabase db) {
        String sqlViagens = "CREATE TABLE viagens(" +
                "id          INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "nome        TEXT    NOT NULL, " +
                "destino     TEXT    NOT NULL, " +
                "data_inicio INTEGER NOT NULL, " +
                "data_fim    INTEGER NOT NULL);";
        db.execSQL(sqlViagens);

        String sqlMomentos = "CREATE TABLE momentos(" +
                "id              INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "viagem_id       INTEGER NOT NULL, " +
                "titulo          TEXT    NOT NULL, " +
                "texto           TEXT, " +
                "data_hora       INTEGER NOT NULL, " +
                "latitude        REAL, " +
                "longitude       REAL, " +
                "endereco        TEXT, " +
                "foto_caminho    TEXT, " +
                "audio_caminho   TEXT, " +
                "direcao_graus   REAL, " +
                "direcao_cardeal TEXT, " +
                "clima           TEXT, " +
                "FOREIGN KEY(viagem_id) REFERENCES viagens(id) ON DELETE CASCADE);";
        db.execSQL(sqlMomentos);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion != newVersion) {
            db.execSQL("DROP TABLE IF EXISTS momentos");
            db.execSQL("DROP TABLE IF EXISTS viagens");
            onCreate(db);
        }
    }

    // =====================================================================
    //  VIAGENS
    // =====================================================================

    public boolean salvarViagem(ViagemModel v) {
        try {
            ContentValues values = new ContentValues();
            values.put("nome", v.getNome());
            values.put("destino", v.getDestino());
            values.put("data_inicio", v.getDataInicio());
            values.put("data_fim", v.getDataFim());
            getWritableDatabase().insert("viagens", null, values);
            return true;
        } catch (Exception e) {
            msmErro = e.getMessage();
            return false;
        }
    }

    public boolean alterarViagem(ViagemModel v) {
        try {
            ContentValues values = new ContentValues();
            values.put("nome", v.getNome());
            values.put("destino", v.getDestino());
            values.put("data_inicio", v.getDataInicio());
            values.put("data_fim", v.getDataFim());
            String[] args = {String.valueOf(v.getId())};
            getWritableDatabase().update("viagens", values, "id=?", args);
            return true;
        } catch (Exception e) {
            msmErro = e.getMessage();
            return false;
        }
    }

    /** Exclui a viagem; os momentos dela somem junto (ON DELETE CASCADE). */
    public boolean excluirViagem(ViagemModel v) {
        try {
            // guarda os momentos antes, para depois apagar as fotos e os áudios deles
            List<MomentoModel> momentos = listarMomentos(v.getId(), "");
            String[] args = {String.valueOf(v.getId())};
            getWritableDatabase().delete("viagens", "id=?", args);
            for (MomentoModel m : momentos) {
                apagarArquivosDoMomento(m);
            }
            return true;
        } catch (Exception e) {
            msmErro = e.getMessage();
            return false;
        }
    }

    /**
     * Lista as viagens, da mais recente para a mais antiga.
     * Se "filtro" não for vazio, procura no nome OU no destino (busca da tela inicial).
     * A subconsulta (SELECT COUNT...) traz quantos momentos cada viagem tem.
     */
    public List<ViagemModel> listarViagens(String filtro) {
        List<ViagemModel> lista = new ArrayList<>();
        String sql = "SELECT v.id, v.nome, v.destino, v.data_inicio, v.data_fim, " +
                "(SELECT COUNT(*) FROM momentos m WHERE m.viagem_id = v.id) AS qtd " +
                "FROM viagens v " +
                "WHERE v.nome LIKE ? OR v.destino LIKE ? " +
                "ORDER BY v.data_inicio DESC, v.id DESC";
        String like = "%" + filtro + "%";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[]{like, like});
        try {
            while (c.moveToNext()) {
                ViagemModel v = new ViagemModel();
                v.setId(c.getLong(c.getColumnIndexOrThrow("id")));
                v.setNome(c.getString(c.getColumnIndexOrThrow("nome")));
                v.setDestino(c.getString(c.getColumnIndexOrThrow("destino")));
                v.setDataInicio(c.getLong(c.getColumnIndexOrThrow("data_inicio")));
                v.setDataFim(c.getLong(c.getColumnIndexOrThrow("data_fim")));
                v.setQtdMomentos(c.getInt(c.getColumnIndexOrThrow("qtd")));
                lista.add(v);
            }
        } finally {
            c.close(); // sempre fechar o Cursor
        }
        return lista;
    }

    // =====================================================================
    //  MOMENTOS
    // =====================================================================

    /** Monta os valores de um momento (usado tanto no INSERT quanto no UPDATE). */
    private ContentValues valoresDoMomento(MomentoModel m) {
        ContentValues values = new ContentValues();
        values.put("viagem_id", m.getViagemId());
        values.put("titulo", m.getTitulo());
        values.put("texto", m.getTexto());
        values.put("data_hora", m.getDataHora());
        values.put("latitude", m.getLatitude());          // null vira NULL no banco
        values.put("longitude", m.getLongitude());
        values.put("endereco", m.getEndereco());
        values.put("foto_caminho", m.getFotoCaminho());
        values.put("audio_caminho", m.getAudioCaminho());
        values.put("direcao_graus", m.getDirecaoGraus());
        values.put("direcao_cardeal", m.getDirecaoCardeal());
        values.put("clima", m.getClima());
        return values;
    }

    /** Salva o momento e devolve o id gerado (ou -1 se der erro). */
    public long salvarMomento(MomentoModel m) {
        try {
            return getWritableDatabase().insert("momentos", null, valoresDoMomento(m));
        } catch (Exception e) {
            msmErro = e.getMessage();
            return -1;
        }
    }

    public boolean alterarMomento(MomentoModel m) {
        try {
            String[] args = {String.valueOf(m.getId())};
            getWritableDatabase().update("momentos", valoresDoMomento(m), "id=?", args);
            return true;
        } catch (Exception e) {
            msmErro = e.getMessage();
            return false;
        }
    }

    public boolean excluirMomento(MomentoModel m) {
        try {
            String[] args = {String.valueOf(m.getId())};
            getWritableDatabase().delete("momentos", "id=?", args);
            apagarArquivosDoMomento(m);
            return true;
        } catch (Exception e) {
            msmErro = e.getMessage();
            return false;
        }
    }

    /** Apaga do aparelho a foto e o áudio do momento (o banco guarda só o caminho). */
    private void apagarArquivosDoMomento(MomentoModel m) {
        Util.apagarArquivo(m.getFotoCaminho());
        Util.apagarArquivo(m.getAudioCaminho());
    }

    /** Lista os momentos de uma viagem (mais recentes primeiro), com filtro opcional no título/texto. */
    public List<MomentoModel> listarMomentos(long viagemId, String filtro) {
        List<MomentoModel> lista = new ArrayList<>();
        String like = "%" + filtro + "%";
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM momentos WHERE viagem_id = ? AND (titulo LIKE ? OR texto LIKE ?) " +
                        "ORDER BY data_hora DESC",
                new String[]{String.valueOf(viagemId), like, like});
        try {
            while (c.moveToNext()) {
                lista.add(cursorParaMomento(c));
            }
        } finally {
            c.close();
        }
        return lista;
    }

    /** Busca um momento pelo id (devolve null se não existir mais). */
    public MomentoModel buscarMomento(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM momentos WHERE id = ?", new String[]{String.valueOf(id)});
        try {
            if (c.moveToFirst()) {
                return cursorParaMomento(c);
            }
        } finally {
            c.close();
        }
        return null;
    }

    /** Converte a linha atual do Cursor em um MomentoModel. */
    private MomentoModel cursorParaMomento(Cursor c) {
        MomentoModel m = new MomentoModel();
        m.setId(c.getLong(c.getColumnIndexOrThrow("id")));
        m.setViagemId(c.getLong(c.getColumnIndexOrThrow("viagem_id")));
        m.setTitulo(c.getString(c.getColumnIndexOrThrow("titulo")));
        m.setTexto(c.getString(c.getColumnIndexOrThrow("texto")));
        m.setDataHora(c.getLong(c.getColumnIndexOrThrow("data_hora")));

        // Campos opcionais: antes de ler, confere se não é NULL
        int iLat = c.getColumnIndexOrThrow("latitude");
        if (!c.isNull(iLat)) m.setLatitude(c.getDouble(iLat));
        int iLon = c.getColumnIndexOrThrow("longitude");
        if (!c.isNull(iLon)) m.setLongitude(c.getDouble(iLon));
        m.setEndereco(c.getString(c.getColumnIndexOrThrow("endereco")));
        m.setFotoCaminho(c.getString(c.getColumnIndexOrThrow("foto_caminho")));
        m.setAudioCaminho(c.getString(c.getColumnIndexOrThrow("audio_caminho")));
        int iDir = c.getColumnIndexOrThrow("direcao_graus");
        if (!c.isNull(iDir)) m.setDirecaoGraus(c.getFloat(iDir));
        m.setDirecaoCardeal(c.getString(c.getColumnIndexOrThrow("direcao_cardeal")));
        m.setClima(c.getString(c.getColumnIndexOrThrow("clima")));
        return m;
    }
}
