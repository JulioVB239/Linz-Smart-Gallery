# Lins Smart Gallery — Arquitetura Técnica

## 1. Objetivo

O Lins Smart Gallery é uma galeria Android focada em:

- alta velocidade de abertura e navegação;
- organização eficiente de bibliotecas grandes;
- ferramentas de gerenciamento de armazenamento;
- segurança em operações sobre arquivos;
- comportamento previsível;
- baixa incidência de erros, arquivos fantasmas e inconsistências de indexação.

A arquitetura deve priorizar estabilidade e desempenho antes da inclusão de funcionalidades avançadas como reconhecimento de imagem, OCR ou pesquisa por IA.

---

## 2. Stack principal

### Plataforma

- Android nativo
- Kotlin

### Interface

- Jetpack Compose
- Material 3

### Arquitetura

- MVVM
- Repository Pattern
- separação entre camada de dados, domínio e interface

### Persistência local

- Room

### Indexação de mídia

- Android MediaStore

### Carregamento de imagens

Candidato inicial:

- Coil 3

Alternativas a serem testadas:

- `ContentResolver.loadThumbnail()`
- Glide

A escolha definitiva deverá ser feita através de benchmark no dispositivo real.

### Paginação e listas

- Paging 3
- LazyVerticalGrid
- LazyColumn quando necessário

### Reprodução de vídeo

- AndroidX Media3

---

# 2.1. Índice persistente da fase 1.1

O índice acelerador é implementado com Room 2.8.4 e geração de código via KSP 2.3.9. O `MediaStore` permanece como fonte de verdade; o banco `linz-media-index.db` é armazenamento privado e descartável de metadados, sem bitmaps ou bytes das mídias.

`MediaEntity` usa a combinação de tipo e ID como chave primária e persiste URI, tipo MIME, tamanho conhecido, datas normalizadas, data efetiva, dimensões, duração, pasta e gerações do MediaStore. Há índices SQL em `effectiveDate`, `mediaType`, `sizeBytes`, `bucketId` e `generationModified`. O DAO fornece upsert em lote, leitura ordenada, contagem/agregação, busca e remoção exclusivamente de referências locais.

O fluxo de primeira população consulta imagens e vídeos em dois lotes, mapeia fora de transação e executa uma transação Room curta para substituir o índice com upserts em lotes. No Moto G 5G Plus/API 30, 34.034 itens foram indexados em 4.013 ms: 1.308 ms de consulta, 32 ms de mapeamento e 2.661 ms de escrita. O banco e seus arquivos WAL/SHM ocuparam aproximadamente 21,8 MB imediatamente após a primeira população. Essa medição é de bootstrap; a retirada da consulta completa do caminho crítico é responsabilidade das fases 1.2/1.3.

---

# 2.2. Fast start e sincronização incremental das fases 1.2/1.3

Quando há estado de sincronização confiável e compatível com o escopo atual de permissão, a abertura consulta uma projeção Room enxuta para a grid (`id`, URI, nome, MIME, tipo, duração e data efetiva) e a agregação SQL. Todos os metadados completos continuam persistidos na `MediaEntity`; a projeção reduz somente a materialização do caminho crítico. A grid antiga permanece disponível enquanto a verificação do MediaStore acontece em background.

O estado privado de sincronização persiste versão do MediaStore, geração observada, escopo de acesso, status e timestamp diagnóstico. Mudança de versão, geração regressiva, estado ausente/incompleto, banco vazio ou mudança de escopo força full sync. Na API 30+, uma geração maior consulta itens com `GENERATION_MODIFIED` superior à geração anterior e compara uma projeção leve de URIs para detectar referências removidas. Na API 29, onde geração não está disponível, a estratégia conservadora é full sync. O estado só é confirmado após a transação Room terminar.

`ContentObserver` observa as coleções oficiais de imagens e vídeos. Eventos são coalescidos por 1,5 s e encaminhados ao mesmo sincronizador protegido por `Mutex`; não há duas escritas concorrentes. Alterações pequenas são aplicadas em uma transação curta e mescladas no snapshot em memória. Remover uma referência do Room nunca exclui a mídia correspondente.

No Moto G 5G Plus/API 30 com 34.034 mídias, cold start repetido com índice existente registrou: Activity 1.119 ms, leitura Room 640 ms, dados 653 ms, primeira thumbnail 742 ms e viewport 850 ms. Retorno quente preservando o processo: 91 ms. Sync sem mudanças: 7 ms. Uma adição externa descartável levou 711 ms e uma remoção externa da mesma mídia levou 656 ms. Em scroll comparável de 989 frames: 1,62% de jank, p95 11 ms, p99 25 ms e zero missed vsync.

---

# 2.3. Organização da galeria na fase 2

`GalleryOrganizer` é uma transformação pura executada no `Dispatchers.Default` e cacheada pela ViewModel. Ela produz grupos estáveis que referenciam os mesmos `MediaItem`, sem ordenar durante composição. São suportados nenhum agrupamento, ano, mês, dia e pasta, combinados com mais recentes, mais antigos, maiores, menores, nome A–Z e nome Z–A. A ordenação sempre ocorre dentro de cada grupo.

A projeção Room do fast start inclui somente os campos necessários à grid, organização e detalhes básicos, incluindo tamanho, data efetiva, dimensões e pasta. As preferências ficam em `SharedPreferences` privado, separadas do índice e restauradas na próxima abertura. No Moto/API 30 com 34.034 itens, Ano levou 227 ms, Dia 122 ms, Pasta 71 ms e Mês + Maiores 342 ms.

---

# 2.4. Visualizador de mídia da fase 3

O visualizador usa um `HorizontalPager` sobre a mesma lista ordenada produzida por `GalleryOrganizer`, sem nova consulta ao MediaStore. A posição da `LazyVerticalGrid` é preservada ao abrir e fechar. Imagens são carregadas pelo Coil em `ContentScale.Fit`; gestos de pinça, pan e duplo toque controlam uma transformação local e o pager continua disponível quando a imagem está em escala normal. As páginas vizinhas são pré-compostas em um buffer de um item.

Vídeos usam AndroidX Media3 1.10.1 e `ExoPlayer`. Somente a página ativa possui player; ao trocar de página ou fechar a tela ele é liberado. O `PlayerView` fornece play, pause, posição, duração e seek automáticos. O painel de detalhes é estritamente informativo e mostra apenas metadados já presentes no índice.

No Moto G 5G Plus/API 30, abrir um vídeo até compor o visualizador levou 335 ms e o primeiro frame 551 ms em uma medição representativa. Durante navegação entre três vídeos e uma imagem, somente um player permaneceu ativo. No vídeo, foram medidos 184.429 KB de PSS e 300.808 KB de RSS; na imagem ampliada com detalhes, 209.134 KB de PSS e 326.752 KB de RSS.

# 2.5. Seleção somente leitura da fase 4

A seleção é estado efêmero da interface, identificado pela chave estável formada por tipo de mídia e ID. Long press inicia o modo, toques alternam itens, e ações explícitas selecionam o grupo atual ou toda a lista organizada. O estado é reconciliado quando o snapshot muda, evitando manter referências que já desapareceram do índice.

O resumo usa `Long` para somar apenas tamanhos conhecidos e informa separadamente itens sem tamanho. A seleção não abre URIs, não consulta arquivos individualmente e não oferece compartilhar, excluir, mover, copiar ou renomear. Selecionar 34.034 referências e um grupo anual com 10.086 referências foi validado no Moto/API 30; a seleção completa exibiu 68,1 GB conhecidos. Com cache aquecido, o roteiro final de scroll registrou 0,37% de jank em 1.094 frames, p95 de 11 ms, p99 de 15 ms e zero missed vsync.

# 2.6. Navegação, filtros e álbuns

A navegação principal possui os destinos `Tudo` e `Álbuns`. `GalleryScope.AllMedia` e `GalleryScope.Album` alimentam a mesma pipeline de filtro, organização e apresentação; não existe uma segunda implementação da galeria. Álbuns são agregados em uma única passagem pelo snapshot indexado, usando `bucketId`, nome do bucket e `relativePath`, com capa mais recente, contagem e tamanho. Não há query por álbum nem varredura do filesystem.

`GalleryPresentation` combina escopo, tipo (`Todos`, imagens estáticas, vídeos e GIFs), período e busca por `displayName`. A transformação ocorre em `Dispatchers.Default`, é cacheada junto da organização e não roda durante scroll ou abertura de menus. A busca tem debounce de 300 ms. O filtro de tipo é persistido junto com agrupamento e ordenação em preferências privadas; busca e período voltam ao estado neutro. A mesma preferência global é reutilizada em Tudo e nos álbuns, evitando manter configurações para milhares de buckets.

A `TopAppBar` permanece fixa e concentra agrupamento, ordenação, filtros, busca e atualização no menu de três pontos. Estados separados de `LazyGridState` preservam Tudo, lista de álbuns e o álbum atual. O fast scroll mapeia o progresso para a lista lazy já filtrada, considera headers de grupos, atualiza uma bubble conforme data/tamanho/nome/pasta e usa atualizações conflated/throttled; thumbnails são canceladas durante o arraste e retomadas apenas na viewport final.

No primeiro frame com cache Room, a lista já ordenada por data do banco é emitida imediatamente. Quando a preferência persistida exige uma transformação cara, como Mês + Maiores, a organização definitiva é aplicada em background após 750 ms. Isso mantém os dados fora do caminho crítico sem perder a preferência. No Moto/API 30, a medição final registrou dados em 1.193 ms, primeira thumbnail em 1.323 ms e viewport definitiva em 1.938 ms; a leitura Room dessa execução levou 949 ms.

Toda apresentação de armazenamento usa o formatter decimal central: 1 KB = 1.000 bytes, com B/KB/MB/GB/TB, precisão adaptativa e locale do dispositivo. O resumo read-only de uma seleção mostra tamanho total como informação principal, tipos, GIFs, intervalo de datas, quantidade de pastas e apenas propriedades comuns.

# 3. Fonte de verdade

O armazenamento real e o MediaStore serão considerados a fonte de verdade dos arquivos.

O banco Room será utilizado como:

- índice acelerador;
- cache de metadados;
- estrutura para agrupamentos;
- estrutura para ordenações;
- estrutura para análise de armazenamento.

O banco local nunca poderá ser considerado autoridade suficiente para executar uma operação destrutiva.

Antes de mover, excluir, renomear ou modificar um arquivo, a URI deverá ser validada novamente através do Android.

---

# 4. Fluxo principal de dados

```text
Armazenamento do dispositivo
        ↓
Android MediaStore
        ↓
MediaStoreDataSource
        ↓
MediaRepository
        ↓
Room / índice local
        ↓
ViewModel
        ↓
Jetpack Compose
```

---

# 5. Primeira indexação

Na primeira execução:

1. solicitar permissões necessárias;
2. consultar o MediaStore;
3. coletar metadados;
4. criar o índice local;
5. exibir a galeria progressivamente;
6. carregar somente miniaturas necessárias para a viewport.

Não é permitido esperar o processamento completo de todas as miniaturas antes de mostrar a interface.

---

# 6. Inicializações seguintes

Fluxo desejado:

```text
Abrir aplicativo
      ↓
Consultar índice Room
      ↓
Exibir galeria imediatamente
      ↓
Verificar alterações no MediaStore
      ↓
Sincronizar somente diferenças
```

A sincronização não deve bloquear a interface.

---

# 7. Sincronização incremental

Usar mecanismos disponíveis no MediaStore para evitar reindexação completa.

Prioridades:

- `MediaStore.getVersion()`
- `MediaStore.getGeneration()`
- `GENERATION_ADDED`
- `GENERATION_MODIFIED`
- `ContentObserver`

O objetivo é detectar apenas:

- arquivos adicionados;
- arquivos alterados;
- arquivos removidos.

Uma reindexação completa só deverá ocorrer quando houver motivo técnico real.

---

# 8. Modelo de mídia

Estrutura inicial sugerida:

```text
MediaItem

id
contentUri
displayName
mimeType

sizeBytes

dateTaken
dateAdded
dateModified

width
height

duration

relativePath
bucketId
bucketName

generationAdded
generationModified

isFavorite
isTrashed
```

Campos poderão ser expandidos conforme a evolução do projeto.

---

# 9. Agrupamentos

O aplicativo deverá suportar inicialmente agrupamentos por:

- ano;
- mês;
- dia;
- pasta;
- álbum;
- tipo de mídia.

Agrupamentos posteriores poderão incluir:

- extensão;
- tamanho;
- resolução;
- duração;
- origem.

---

# 10. Ordenação

Ordenações iniciais:

- mais recente;
- mais antigo;
- maior arquivo primeiro;
- menor arquivo primeiro;
- nome A–Z;
- nome Z–A.

Posteriormente:

- resolução;
- duração do vídeo;
- data de modificação.

O usuário deve poder combinar agrupamento e ordenação.

Exemplo:

```text
Agrupar por mês
+
ordenar internamente por tamanho
```

---

# 11. Análise de armazenamento

O aplicativo deverá permitir consultas agregadas.

Exemplo:

```text
2026 — 64,2 GB

2025 — 39,8 GB

2024 — 18,7 GB
```

Dentro de um ano:

```text
Dezembro — 4,1 GB
Novembro — 8,7 GB
Outubro — 2,2 GB
```

Dentro de um mês:

```text
4,8 GB
2,7 GB
1,1 GB
680 MB
...
```

Esse módulo será uma das principais diferenças do aplicativo em relação a galerias tradicionais.

---

# 12. Carregamento de miniaturas

A interface deve priorizar percepção de velocidade.

Estratégia:

```text
viewport atual
+
buffer de próximas mídias
+
prefetch
```

Evitar:

- carregar milhares de miniaturas de uma vez;
- decodificar imagens em resolução original para a grid;
- bloquear a interface aguardando thumbnails;
- exibir grandes áreas vazias por longos períodos.

---

# 13. Cache

Estrutura prevista:

```text
RAM
 ↓
cache em disco
 ↓
MediaStore / arquivo original
```

O cache deve ser tratado como descartável.

Nenhum arquivo original dependerá do cache para existir ou ser localizado.

---

# 14. Paginação

Grandes bibliotecas devem utilizar paginação.

Objetivo:

- reduzir uso de memória;
- reduzir custo de consultas;
- melhorar scroll;
- manter desempenho em bibliotecas com dezenas de milhares de mídias.

---

# 15. Estrutura inicial de módulos

```text
app/

data/
├── mediastore/
├── database/
├── repository/
└── cache/

domain/
├── model/
├── usecase/
└── validation/

media/
├── image/
├── thumbnail/
├── video/
└── metadata/

operations/
├── trash/
├── delete/
├── move/
├── copy/
└── rename/

safety/
├── OperationValidator
├── ConfirmationManager
└── SessionSafetyManager

ui/
├── gallery/
├── albums/
├── viewer/
├── cleaner/
├── storage/
└── settings/
```

A estrutura poderá ser convertida futuramente para módulos Gradle separados se o tamanho do projeto justificar.

---

# 16. Operações sobre arquivos

Fluxo obrigatório:

```text
UI
 ↓
Use Case
 ↓
OperationValidator
 ↓
MediaRepository
 ↓
Android / MediaStore
 ↓
Resultado
 ↓
Atualização do índice
```

Nenhuma ViewModel ou tela poderá executar exclusão diretamente.

---

# 17. Permissões

O aplicativo deverá lidar corretamente com:

- acesso completo;
- acesso parcial;
- ausência de permissão.

Permissões esperadas:

- `READ_MEDIA_IMAGES`
- `READ_MEDIA_VIDEO`

Outras permissões somente deverão ser adicionadas quando houver necessidade concreta.

Evitar permissões excessivas.

---

# 18. Desempenho

Desempenho será requisito mensurável.

Metas iniciais no dispositivo de referência:

| Teste | Objetivo |
|---|---:|
| Exibir primeira interface | < 500 ms quando possível |
| Galeria utilizável com índice existente | < 1 s |
| Trocar ordenação | < 300 ms |
| Abrir agrupamento | < 300 ms |
| Selecionar 1.000 itens | sem travamento |
| Scroll | sem jank perceptível |

Esses valores são metas internas e deverão ser medidos em dispositivo real.

---

# 19. Benchmark

Ferramentas previstas:

- Android Studio Profiler
- Macrobenchmark
- Baseline Profiles
- métricas de startup
- uso de RAM
- CPU
- tempo de consulta
- tempo de carregamento de thumbnail

Testes deverão ser feitos com bibliotecas progressivamente maiores.

Referências:

```text
10.000 mídias
25.000 mídias
50.000 mídias
```

---

# 20. Regra de evolução

A arquitetura deve favorecer código simples, verificável e testável.

Novas funcionalidades devem entrar apenas quando:

- a base atual estiver estável;
- não houver regressões graves;
- benchmarks permanecerem aceitáveis;
- operações de arquivo continuarem seguras.

---

# 21. Implementação técnica das fases 0.2 e 0.3

Durante o laboratório técnico, antes da introdução do Room, o fluxo implementado é:

```text
Jetpack Compose
      ↓
MediaLibraryViewModel
      ↓
MediaRepository
      ↓
MediaStoreDataSource
      ↓
ContentResolver / MediaStore
```

O `MediaPermissionManager` concentra as diferenças de permissão entre versões do Android e expõe à interface um estado simples de acesso completo, parcial ou negado.

A consulta inicial é estritamente somente leitura e utiliza no máximo duas queries em lote: uma para imagens e outra para vídeos. As projeções são explícitas. Não são abertos streams, arquivos, thumbnails ou metadados EXIF individualmente.

Datas são normalizadas na fronteira do `MediaStoreDataSource`:

- `DATE_ADDED`: segundos Unix convertidos para milissegundos;
- `DATE_MODIFIED`: segundos Unix convertidos para milissegundos;
- `DATE_TAKEN`: mantido em milissegundos Unix.

Tamanhos ausentes permanecem desconhecidos (`null`) no modelo e são contabilizados separadamente. Eles não são inventados como zero. O Room, a sincronização incremental e o `ContentObserver` permanecem fora desta fase.

---

# 22. Implementação provisória da fase 0.4

A primeira grid usa `LazyVerticalGrid` com colunas adaptativas e consome a lista já produzida pelo `MediaRepository`. A ordenação inicial é global e decrescente por uma data efetiva normalizada: `DATE_TAKEN` válida, depois `DATE_ADDED`, depois `DATE_MODIFIED`; itens sem qualquer data válida ficam ao final.

O backend provisório de miniaturas é Coil 3.5.0, isolado pela interface `ThumbnailLoader`. Um único `ImageLoader` é compartilhado pela Activity, com cache de memória limitado a 10% da memória disponível, preferência por `RGB_565` quando a mídia não possui transparência, cache descartável no diretório privado do aplicativo e `VideoFrameDecoder` para vídeos. `AsyncImage` resolve o tamanho a partir das restrições da célula, cancela requisições que saem da composição e aplica `ContentScale.Crop`. A decisão permanece provisória até uma comparação posterior com `ContentResolver.loadThumbnail()`.

Para reduzir jank no dispositivo de referência, o loader limita a duas as decodificações de bitmap simultâneas.

A instrumentação `GalleryBenchmarkTracker` mede com relógio monotônico o primeiro estado com dados, a primeira thumbnail e o preenchimento das células inicialmente visíveis. Ela não altera nem consulta individualmente os arquivos. Falhas de thumbnail permanecem locais à célula e são registradas sem nome ou caminho da mídia.

---

# 23. Decisão de thumbnails da fase 0.5

O backend principal passa a ser `MediaStoreThumbnailLoader`, baseado em `ContentResolver.loadThumbnail()`. Coil 3.5.0 permanece implementado atrás da mesma interface exclusivamente como alternativa de benchmark. A seleção de laboratório é feita por extra de Intent e não cria condicionais na grid.

No Moto G 5G Plus/API 30, com 34.034 mídias, o backend direto reduziu jank de 5,62% para 1,89%, p95 de 18 ms para 11 ms e p99 de 48 ms para 24 ms. A primeira viewport fria foi de 3.029 ms no Coil e 1.435 ms no backend direto. Após scroll equivalente, a memória ficou próxima: 202.479 KB PSS/104.956 KB Graphics no Coil e 209.395 KB PSS/103.108 KB Graphics no backend direto.

O backend direto usa duas threads, `CancellationSignal`, LRU privado de aproximadamente 3,1% da heap e thumbnails solicitadas a 75% da dimensão física da célula, com mínimo de 128 px. Vídeos e imagens seguramente opacas são compactados para `RGB_565`; PNG/WebP preservam configuração com alpha. Falha ou cancelamento de uma célula não remove nem altera a mídia. O cache do sistema MediaStore não foi limpo durante os ensaios por não pertencer ao LINZ.

---

# 24. Pipeline de operações de mídia

As operações seguem uma única linha arquitetural:

```text
Compose / MediaViewer
        ↓ pedido declarativo
MediaLibraryViewModel
        ↓
MediaOperationCoordinator
        ↓
OperationValidator ──→ MediaStoreOperationDataSource (revalidação)
        ↓ confirmação LINZ
ActivityResult / PendingIntent oficial do Android
        ↓
execução e verificação fora da main thread
        ↓
MediaRepository sync → Room → UI
```

`MediaStoreOperationDataSource` é a única camada que cria consentimentos oficiais ou escreve na biblioteca. O coordenador implementa single operation state, chunking, cancelamento e resultados parciais. A UI não conhece `ContentResolver`. O Room não é autoridade operacional.

Renomear/mover alteram somente metadados autorizados e verificam o resultado. Copiar usa publicação em duas fases com `IS_PENDING`; trash/restore/delete são verificados por nova consulta ao MediaStore. Consentimentos de API 30 são serializados em lotes de 100, e cópias usam concorrência limitada por grupos de 16.

# 25. Seleção por arraste e auto-scroll

`dragMediaSelection` mantém uma `DragSelectionSession` por gesto. Long press em item não selecionado entra em modo selecionar; em item selecionado entra em modo desselecionar. O conjunto `visited` impede alternância caótica quando o dedo retorna. Segmentos horizontais, verticais e diagonais são amostrados entre eventos para não pular células.

As zonas superior e inferior controlam um único loop de auto-scroll por gesto, com velocidade proporcional à proximidade da borda. O loop continua a resolução das células atravessadas, usa escopo ligado à composição e não cria coroutine por pixel. Keys e `contentType` da grid permanecem estáveis.

# 26. Densidade estrutural das grids

A pinça altera `GridCells.Fixed`, não escala bitmaps. A mídia possui níveis discretos de 2 a 6 colunas; álbuns, de 2 a 4. Thresholds acumulados de 1,20 e 0,83 fornecem histerese. Antes da troca é capturada uma âncora visível, que é reposicionada após o regrid para preservar aproximadamente a região atual.

`GalleryPreferencesStore` persiste separadamente `mediaGridColumns` e `albumGridColumns`. Seleção, busca, filtro, agrupamento e escopo do álbum não são reconstruídos durante a mudança de densidade.

# 27. Ordenação independente de álbuns

`AlbumSortMode` possui oito modos: nome crescente/decrescente, tamanho crescente/decrescente, quantidade crescente/decrescente e recente/antigo. Recência é a maior data efetiva entre as mídias do álbum. A preferência é persistida separadamente da ordenação das mídias internas.

A agregação dos álbuns é feita em uma passagem sobre a lista já carregada e o resultado é memorizado pelo par lista/modo, evitando N+1 queries. A tela apenas ordena os resumos agregados; ela não consulta o MediaStore por card.
