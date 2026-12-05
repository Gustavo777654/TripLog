# TripLog - Diário de Viagens

Trabalho de Programação III (UEMG Passos). App Android em **Java** (XML + `findViewById`, SQLite, `ListView`) para registrar os momentos de cada viagem.

## Recursos do aparelho usados
| Recurso | Onde | Classes do Android |
|---|---|---|
| GPS | Novo momento | `LocationManager`, `LocationListener`, `Geocoder` |
| Mapa e trajeto | Mapa da viagem | osmdroid (`MapView`, `Marker`, `Polyline`), `Location.distanceBetween` |
| Câmera | Novo momento | `MediaStore.ACTION_IMAGE_CAPTURE`, `FileProvider`, `BitmapFactory` |
| Microfone | Novo momento | `MediaRecorder` (gravar + nível de volume), `MediaPlayer` (ouvir) |
| Giroscópio e bússola | Novo momento e tela "Apontar direção" | `SensorManager`, `Sensor.TYPE_GYROSCOPE`, `TYPE_ROTATION_VECTOR`, `GeomagneticField` |
| Internet | Clima, Wikipédia e câmbio | `HttpURLConnection` em `Thread`, `org.json`, `ConnectivityManager` |
| Armazenamento | Viagens e momentos | `SQLiteOpenHelper` (DAO), `SharedPreferences` (unidade de temperatura e total de gastos) |

## Funcionalidades
- Viagens: criar, editar, excluir e buscar (toque longo na lista).
- Momentos: título, texto, data/hora automática, local, endereço, foto, nota de voz, direção e clima.
- Permissões em tempo de execução (localização, câmera e microfone) com explicação e tratamento de negativa.
- Mapa com os momentos e a distância percorrida entre eles.
- Clima do local pela API Open-Meteo (sem chave), com unidade °C/°F configurável.
- Resumo do destino pela API da Wikipédia em português.
- Calculadora de câmbio e gastos com cotação da AwesomeAPI.
- Sem internet: mensagens claras, o app continua funcionando.

## Como executar
1. No Android Studio: File > Open e escolha a pasta `TripLog`.
2. Aguarde o Gradle Sync (precisa de internet na primeira vez).
3. Escolha um emulador ou celular e clique em Run.

No emulador: `...` (Extended controls) > **Location** para simular o GPS e > **Virtual sensors** para girar o aparelho.
