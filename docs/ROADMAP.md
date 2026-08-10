# Lins Smart Gallery — Roadmap

## Objetivo do roadmap

O desenvolvimento será incremental.

Cada etapa deve estar funcional e testada antes de avançar.

O foco inicial será:

1. desempenho;
2. indexação;
3. navegação;
4. gerenciamento;
5. segurança.

Recursos avançados de IA ficam fora da primeira versão.

---

# Fase 0 — Laboratório técnico

Objetivo:

Validar a arquitetura antes de construir o aplicativo completo.

## 0.1 — Projeto Android

- criar projeto Kotlin;
- configurar Jetpack Compose;
- configurar Material 3;
- configurar Git;
- verificar build;
- instalar no dispositivo físico.

Resultado esperado:

```text
Lins Smart Gallery abre no celular.
```

---

## 0.2 — Permissões

Status em 2026-08-07: implementação concluída e validada por build, testes unitários e lint. Teste em dispositivo físico pendente por ausência de dispositivo via ADB.

Implementar:

- acesso a imagens;
- acesso a vídeos;
- tratamento de permissão negada;
- tratamento de acesso parcial.

Resultado esperado:

O aplicativo conhece corretamente o nível de acesso disponível.

---

## 0.3 — MediaStore

Status em 2026-08-07: consulta em lote somente leitura implementada para imagens e vídeos, com metadados e estatísticas agregadas. Build, testes unitários e lint concluídos; números reais e tempo no dispositivo pendentes por ausência de dispositivo via ADB.

Consultar:

- imagens;
- vídeos;
- quantidade de mídias;
- tamanho total;
- nome;
- data;
- tamanho;
- dimensões;
- duração.

Nenhuma operação de escrita nesta fase.

---

## 0.4 — Primeira grid

Status em 2026-08-07: concluída e validada no Motorola Moto G 5G Plus com Android 11/API 30. Grid adaptativa de 3 colunas, imagens e vídeos reais, duração de vídeo, placeholder/erro isolado, scroll e retorno ao topo foram testados. Coil 3.5.0 permanece uma escolha provisória atrás de `ThumbnailLoader`. Build, testes unitários e lint passaram; nenhuma operação sobre a biblioteca além de leitura foi adicionada.

Criar:

- LazyVerticalGrid;
- thumbnails;
- scroll;
- suporte a imagens;
- suporte visual a vídeos.

Comparar:

- `loadThumbnail()`;
- Coil;
- outras alternativas se necessário.

---

## 0.5 — Benchmark inicial

Status em 2026-08-07: concluída no Moto G 5G Plus/API 30 com 34.034 mídias acessíveis. Coil 3.5.0 e `ContentResolver.loadThumbnail()` foram comparados com a mesma grid e roteiro. O backend direto foi escolhido: cold first thumbnail 1.320 ms e viewport 1.435 ms; 1,89% de jank, p95 11 ms e p99 24 ms; 209.395 KB PSS e 103.108 KB Graphics após scroll. Coil registrou first thumbnail 1.423 ms, viewport 3.029 ms; 5,62% de jank, p95 18 ms e p99 48 ms; 202.479 KB PSS e 104.956 KB Graphics. CPU detalhada e macrobenchmark automatizado continuam pendentes.

Medir no dispositivo físico:

- cold start;
- warm start;
- carregamento inicial;
- primeira thumbnail;
- scroll;
- RAM;
- CPU.

Registrar resultados.

---

# Fase 1 — Índice rápido

## 1.1 — Room

Criar índice local para:

- mídia;
- pastas;
- tamanho;
- datas;
- metadados principais.

---

## 1.2 — Inicialização rápida

Implementar:

```text
Room
↓
interface imediata
↓
sincronização em background
```

---

## 1.3 — Sincronização incremental

Implementar:

- MediaStore generation;
- detecção de novos arquivos;
- alterações;
- remoções;
- ContentObserver.

---

## 1.4 — Testes de escala

Testar progressivamente:

- biblioteca real;
- 10.000 mídias;
- 25.000 mídias;
- 50.000 mídias quando viável.

---

# Fase 2 — Galeria funcional

## 2.1 — Tela principal

Exibir:

- fotos;
- vídeos;
- grid adaptativa.

---

## 2.2 — Ordenação

Implementar:

- mais recente;
- mais antigo;
- maior primeiro;
- menor primeiro;
- nome A–Z;
- nome Z–A.

---

## 2.3 — Agrupamento

Implementar:

- dia;
- mês;
- ano;
- pasta.

---

## 2.4 — Agrupamento + ordenação

Permitir combinações.

Exemplo:

```text
Agrupar por mês
+
ordenar por tamanho dentro de cada mês
```

Essa função é requisito prioritário.

---

# Registro da fase 2

Status em 2026-08-08: concluída e validada no Moto G 5G Plus/API 30 com 34.034 mídias. Agrupamentos nenhum/ano/mês/dia/pasta, seis ordenações, agregados por grupo e persistência foram implementados. O caso prioritário Mês + Maiores levou 342 ms e permaneceu configurado após reinício. Testes unitários, 6 instrumentados, build e lint passaram.

---

# Fase 3 — Visualizador

## 3.1 — Imagens

Implementar:

- abrir imagem;
- swipe;
- zoom;
- double tap;
- orientação adequada;
- voltar para posição anterior da grid.

---

## 3.2 — Vídeos

Implementar com Media3:

- play;
- pause;
- seek;
- duração;
- fullscreen.

---

## 3.3 — Informações

Exibir:

- nome;
- caminho;
- tamanho;
- resolução;
- data;
- MIME type;
- duração;
- URI quando apropriado.

---

## Registro da fase 3

Status em 2026-08-08: concluída e validada no Moto G 5G Plus/API 30. O visualizador fullscreen preserva a ordem atual da galeria e a posição da grid, permite swipe entre imagens e vídeos, zoom por pinça, pan e duplo toque em imagens, e usa Media3 1.10.1 para vídeo com controles automáticos. O painel somente leitura exibe nome, tamanho, resolução, data, pasta, MIME e duração. Em uma medição representativa, a tela de vídeo foi composta em 335 ms e o primeiro frame apareceu em 551 ms. Play/pause, swipe misto, detalhes e liberação do player foram validados; o seek foi implementado pelo controle padrão, mas não foi confirmado pela automação ADB.

---

# Fase 4 — Seleção

Implementar:

- seleção única;
- seleção múltipla;
- selecionar tudo;
- inverter seleção;
- seleção por intervalo;
- seleção de agrupamento inteiro.

Exemplo:

```text
Selecionar todo março de 2025
```

---

## Registro da fase 4

Status em 2026-08-08: concluída e validada no Moto G 5G Plus/API 30. Long press inicia seleção; toques alternam itens; contador e tamanho conhecido total são atualizados; há seleção total, limpeza e seleção de grupo inteiro. Foram testados 1 item, um grupo de 2, um grupo anual de 10.086 e todos os 34.034 itens (68,1 GB conhecidos), sem travamento ou operação sobre mídia. Seleção por intervalo, inversão e compartilhamento ficaram fora desta entrega. Testes unitários, build e lint passaram.

---

## Registro da rodada de navegação read-only

Status em 2026-08-09: App Bar fixa e menus, destinos Tudo/Álbuns, cards agregados, galeria com escopo de álbum, filtros combináveis por tipo/período, busca com debounce, fast scroll interativo, restauração de posições e detalhes agregados de seleção foram implementados. A biblioteca do Moto expôs 49 álbuns; Camera possui 3.876 itens/14,9 GB e seu filtro de vídeos retornou 514 itens em 35 ms. A aba Álbuns ficou pronta em 72 ms e a primeira capa em 110 ms. No cold start final, dados apareceram em 1.193 ms, a primeira thumbnail em 1.323 ms e a viewport definitiva em 1.938 ms. Scroll normal limpo: 3,55% de jank/p95 14 ms; quatro saltos de fast scroll: 10,05%/p95 42 ms. O formatter de tamanho passou a usar unidades decimais e locale pt-BR. O intervalo personalizado permaneceu para etapa posterior, e o fast scroll ainda merece otimização adicional. Nenhuma operação de gerenciamento de arquivos foi introduzida.

---

# Fase 5 — Lixeira

Primeira operação destrutiva do projeto.

Implementar:

- OperationValidator;
- confirmação;
- MediaStore trash;
- tratamento de erro;
- lotes;
- atualização do índice.

Testes rigorosos obrigatórios.

---

# Fase 6 — Gerenciamento de arquivos

Implementar progressivamente:

## 6.1 — Mover

- seleção de destino;
- resumo da operação;
- confirmação;
- validação.

## 6.2 — Copiar

- seleção de destino;
- verificação de espaço;
- tratamento de conflito.

## 6.3 — Renomear

- arquivo único;
- validação de nome;
- conflito de nomes.

## 6.4 — Exclusão permanente

Adicionar somente depois de a lixeira estar estável.

Deve ter confirmação reforçada.

---

# Fase 7 — Análise de armazenamento

Criar área específica para limpeza.

## 7.1 — Por período

Exemplo:

```text
2026 — 64 GB
2025 — 38 GB
2024 — 20 GB
```

---

## 7.2 — Por mês

Exemplo:

```text
Janeiro — 3,8 GB
Fevereiro — 9,4 GB
Março — 2,1 GB
```

---

## 7.3 — Arquivos grandes

Filtros:

- > 10 MB;
- > 50 MB;
- > 100 MB;
- > 500 MB;
- > 1 GB.

---

## 7.4 — Vídeos grandes

Área dedicada para vídeos ordenados por:

- tamanho;
- duração;
- data.

---

# Fase 8 — Ferramentas de produtividade

Possíveis funções:

- filtros personalizados;
- pastas ignoradas;
- atalhos;
- favoritos;
- sessões de limpeza;
- seleção rápida;
- filtros salvos.

---

# Fase 9 — Treemap

Criar representação visual inspirada em analisadores de armazenamento.

Exemplo:

```text
┌──────────────────────┬───────────┐
│                      │           │
│ vídeo 4,8 GB         │ 2,1 GB    │
│                      │           │
├───────────┬──────────┴───────────┤
│ 800 MB    │ fotos                │
└───────────┴──────────────────────┘
```

Quanto maior a área visual:

maior o espaço ocupado.

---

# Fase 10 — Otimização

Adicionar:

- Macrobenchmark;
- Baseline Profiles;
- profiling;
- otimização de queries;
- otimização de thumbnails;
- otimização de memória.

---

# Fase 11 — Estabilidade

Antes da V1:

- corrigir crashes;
- corrigir inconsistências;
- revisar operações destrutivas;
- testar bibliotecas grandes;
- testar mídia corrompida;
- testar permissões;
- testar mudanças externas;
- testar interrupções durante operações.

---

# V1.0 — Uso diário

A V1 será considerada pronta quando possuir:

- galeria rápida;
- fotos;
- vídeos;
- agrupamento;
- ordenação;
- agrupamento + ordenação;
- visualizador;
- seleção múltipla;
- informações de arquivo;
- lixeira;
- mover;
- copiar;
- renomear;
- exclusão permanente segura;
- análise por tamanho e período;
- estabilidade suficiente para uso diário.

---

# Registro das fases 1.2 e 1.3

Status em 2026-08-08: concluídas e validadas no Moto G 5G Plus/API 30. A grid inicia por projeção Room enxuta, mantém conteúdo durante sync e usa versão/geração do MediaStore, estado privado, `GENERATION_MODIFIED`, comparação leve de URIs, `Mutex` e `ContentObserver` com debounce. Cold start repetido: dados 653 ms, primeira thumbnail 742 ms e viewport 850 ms; sync sem mudanças 7 ms. Adição descartável: 711 ms; remoção da mesma mídia: 656 ms. Scroll final comparável: 1,62% de jank em 989 frames. Build, testes unitários e lint passaram; nenhuma operação de escrita em mídia foi adicionada.

---

# Registro da fase 1.1

Status em 2026-08-07: concluída e validada no Moto G 5G Plus/API 30. Room 2.8.4/KSP 2.3.9 persiste 34.034 metadados em armazenamento privado, com índices, upsert em lote, ordenação, agregação e remoção somente de referências locais. A primeira população mediu 1.308 ms de MediaStore, 32 ms de mapeamento, 2.661 ms de escrita e 4.013 ms no total. Build, 3 testes instrumentados, testes unitários e lint passaram.

---

# Fora do escopo inicial

Não priorizar antes da V1:

- reconhecimento facial;
- OCR;
- pesquisa semântica;
- IA generativa;
- sincronização em nuvem;
- edição avançada;
- backup online;
- filtros de imagem;
- criação automática de álbuns por IA.

Esses recursos serão avaliados após a base estar estável.

---

# Critério para avançar fases

Uma fase só deve ser considerada concluída quando:

- compila;
- funciona no dispositivo físico;
- não apresenta bugs críticos conhecidos;
- alterações estão versionadas no Git;
- documentação está atualizada;
- principais fluxos foram testados.

---

# Registro da rodada de operações seguras e UX — 2026-08-10

Implementado e validado no Moto G 5G Plus/API 30:

- `OperationValidator` com revalidação do MediaStore, proteção contra stale data, conflitos e caminhos protegidos;
- `SessionSafetyManager` somente em memória, sem suprimir consentimento Android ou exclusão permanente;
- lixeira e restauração real com Snackbar Desfazer;
- exclusão permanente com aviso reforçado;
- renomear individual com preservação de extensão;
- mover e copiar para destino MediaStore validado, sem sobrescrita silenciosa;
- lotes controlados, resultados parciais e sincronização posterior do índice;
- menus equivalentes na seleção e no visualizador;
- seleção por arraste com modo selecionar/desselecionar, proteção contra retoggle e auto-scroll por borda;
- densidade estrutural persistente de 2–6 colunas para mídias e 2–4 para álbuns;
- oito modos persistentes e independentes de ordenação de álbuns;
- detalhes agregados de seleção múltipla e formatação decimal centralizada de armazenamento.

Validação destrutiva real usou somente arquivos descartáveis `LINZ_TEST`: copiar, renomear, mover, lixeira, restaurar e excluir permanentemente concluíram com sucesso. Foi corrigido durante o teste um falso stale causado pela projeção leve sem `DATE_MODIFIED` e o botão Desfazer do visualizador que ficava atrás da barra de navegação.

Seleção contínua e auto-scroll para baixo foram validados fisicamente com 20 e 101 itens; o ensaio de 101 percorreu 33.927 px em 1.626 passos. O retorno sobre item sem retoggle e o modo desselecionar também foram exercitados. Auto-scroll prolongado para cima e pinça multitoque injetada fisicamente continuam pendentes; os níveis estruturais e sua persistência foram validados pelos controles equivalentes. Compatibilidade API 33/34 foi compilada, porém os consentimentos dessas versões não foram testados neste aparelho API 30.
