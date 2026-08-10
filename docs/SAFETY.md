# Lins Smart Gallery — Regras de Segurança

## 1. Objetivo

Este documento define regras obrigatórias para evitar:

- exclusão acidental;
- movimentação incorreta;
- perda de arquivos;
- alterações silenciosas;
- inconsistência entre interface e armazenamento;
- acesso excessivo ao sistema de arquivos.

Segurança de arquivos deve ter prioridade sobre conveniência.

---

# 2. Princípio fundamental

Nenhuma operação destrutiva ou modificadora pode ocorrer sem uma ação explícita do usuário.

O aplicativo nunca deve automaticamente:

- excluir arquivos;
- mover arquivos;
- copiar arquivos;
- renomear arquivos;
- modificar metadados;
- criar `.nomedia`;
- esconder mídias fisicamente;
- alterar pastas;
- reorganizar arquivos.

---

# 3. Leitura automática

A sincronização automática pode realizar somente operações de leitura.

Permitido:

```text
READ
QUERY
INDEX
CACHE
ANALYZE
```

Não permitido automaticamente:

```text
DELETE
MOVE
RENAME
WRITE
TRASH
```

---

# 4. OperationValidator

Toda operação que altera arquivos deverá obrigatoriamente passar pelo:

```text
OperationValidator
```

Nenhum componente de interface poderá executar uma operação destrutiva diretamente.

Fluxo obrigatório:

```text
Usuário solicita ação
      ↓
OperationValidator
      ↓
Revalidação do arquivo
      ↓
Confirmação
      ↓
Operação
      ↓
Verificação de resultado
      ↓
Atualização da interface
```

---

# 5. Revalidação

Antes de modificar um arquivo:

1. verificar se a URI ainda existe;
2. verificar se o item ainda corresponde ao arquivo esperado;
3. consultar novamente o MediaStore;
4. confirmar que o arquivo ainda está acessível;
5. somente então executar a ação.

O índice Room não pode ser usado sozinho como autoridade para escrita.

---

# 6. Exclusão padrão

A opção principal deve ser:

```text
Mover para a lixeira
```

Sempre que o sistema Android e o tipo de arquivo permitirem.

Exclusão permanente deve ser uma ação secundária.

---

# 7. Exclusão permanente

Deve exigir confirmação específica.

A interface deverá informar:

- número de arquivos;
- tamanho total;
- natureza permanente da ação.

Exemplo:

```text
Excluir permanentemente 84 arquivos?

3,8 GB

Esta operação não poderá ser desfeita.
```

---

# 8. Confirmações

Operações relevantes devem apresentar confirmação.

Exemplos:

### Lixeira

```text
Mover 84 arquivos para a lixeira?

3,8 GB
```

### Mover

```text
Mover 84 arquivos?

Origem:
DCIM/Camera

Destino:
Pictures/Projeto

3,8 GB
```

### Excluir permanentemente

```text
Excluir permanentemente 84 arquivos?

3,8 GB

Esta operação não poderá ser desfeita.
```

---

# 9. Não perguntar novamente

O aplicativo poderá oferecer:

```text
Não perguntar novamente nesta sessão
```

Essa opção deverá:

- funcionar apenas durante a sessão atual;
- ser resetada ao fechar completamente o aplicativo;
- afetar somente confirmações internas do Lins Smart Gallery;
- nunca ignorar confirmações obrigatórias do Android.

Exclusão permanente poderá continuar exigindo confirmação mesmo durante sessões rápidas.

---

# 10. Sessão rápida

Uma sessão rápida poderá reduzir confirmações repetitivas para ações como:

- mover para lixeira;
- mover arquivos;
- copiar arquivos.

Ainda assim:

- o usuário deve ter ativado explicitamente o modo;
- o aplicativo deve mostrar claramente que a sessão rápida está ativa;
- o modo deve ser automaticamente encerrado ao finalizar o aplicativo.

---

# 11. Ações em lote

Operações grandes devem ser tratadas em lotes.

O aplicativo não deve presumir que o Android aceitará listas ilimitadas de URIs.

Fluxo:

```text
seleção total
      ↓
divisão em lotes
      ↓
execução sequencial
      ↓
registro dos resultados
```

Falhas parciais devem ser informadas ao usuário.

Exemplo:

```text
1.984 arquivos movidos para a lixeira.

16 arquivos não puderam ser alterados.
```

---

# 12. Falhas parciais

Nunca assumir sucesso total.

Cada operação deverá produzir um resultado contendo:

- sucesso;
- falha;
- arquivo afetado;
- motivo da falha quando disponível.

A interface deve refletir somente alterações confirmadas.

---

# 13. Pastas protegidas

O aplicativo não deverá tentar modificar áreas privadas ou sensíveis do Android sem necessidade.

Evitar acesso a:

```text
Android/data
Android/obb
dados privados de aplicativos
diretórios internos protegidos
```

A V1 deve trabalhar prioritariamente com mídias disponibilizadas pelo MediaStore.

---

# 14. `.nomedia`

O aplicativo nunca deverá criar, excluir ou modificar arquivos `.nomedia` automaticamente.

Caso futuramente exista uma função para isso:

- deverá ser uma ferramenta avançada;
- deverá explicar as consequências;
- deverá exigir confirmação explícita.

---

# 15. Ocultar conteúdo

Inicialmente, ocultar uma pasta dentro do aplicativo deverá significar apenas:

```text
não mostrar esta pasta na interface do Lins Smart Gallery
```

O aplicativo não deverá:

- mover arquivos;
- criar `.nomedia`;
- alterar o armazenamento.

---

# 16. Banco local

Room é um índice.

Se existir divergência entre:

```text
Room
```

e:

```text
MediaStore
```

o MediaStore prevalece.

Se houver dúvida sobre a existência real de um arquivo, nenhuma operação destrutiva poderá ser executada.

---

# 17. Arquivos fantasmas

O aplicativo deve ser capaz de detectar itens que:

- existem no MediaStore;
- não podem mais ser acessados fisicamente.

Esses itens deverão ser tratados como inconsistências de índice.

Nunca deverão provocar crash.

---

# 18. Arquivos corrompidos

Uma mídia inválida ou corrompida deve:

- falhar isoladamente;
- exibir estado de erro;
- não interromper o carregamento da galeria;
- não causar crash geral.

---

# 19. Erros de thumbnail

Falha na geração de thumbnail não significa que o arquivo deve ser excluído ou considerado inexistente.

A interface deverá diferenciar:

```text
falha de thumbnail
```

de:

```text
arquivo inexistente
```

---

# 20. Undo

Quando tecnicamente possível, operações reversíveis deverão oferecer:

```text
Desfazer
```

Especialmente:

- alterações internas;
- filtros;
- organização visual.

Operações externas devem respeitar as capacidades oferecidas pelo Android.

---

# 21. Logs

Erros técnicos importantes devem ser registrados sem guardar conteúdo privado desnecessário.

Registrar:

- tipo da operação;
- resultado;
- exceção;
- quantidade de itens.

Evitar registrar:

- conteúdo visual;
- dados pessoais;
- metadados desnecessários.

---

# 22. Privacidade

A análise de arquivos será local por padrão.

Nenhuma mídia deve ser:

- enviada para servidores;
- transmitida para IA;
- sincronizada externamente;

sem uma funcionalidade específica e autorização explícita do usuário.

---

# 23. Regra para futuras funções inteligentes

Qualquer recurso futuro de:

- IA;
- reconhecimento facial;
- OCR;
- classificação automática;

deverá ser projetado separadamente e documentar claramente:

- onde ocorre o processamento;
- quais dados são utilizados;
- se existe transmissão externa.

---

# 24. Testes de segurança obrigatórios

Antes de uma versão ser considerada estável, testar:

- exclusão de 1 arquivo;
- exclusão de centenas de arquivos;
- cancelamento da confirmação;
- mover arquivos;
- mover arquivos entre pastas;
- arquivo removido por outro aplicativo;
- arquivo renomeado externamente;
- arquivo corrompido;
- perda de permissão;
- seleção muito grande;
- falha parcial;
- armazenamento quase cheio;
- aplicativo fechado durante operação.

---

# 25. Bugs considerados críticos

Os seguintes problemas bloqueiam qualquer versão estável:

- arquivo excluído sem solicitação;
- arquivo movido para destino errado;
- arquivo ocultado fisicamente sem autorização;
- seleção diferente da exibida ao usuário;
- exclusão de item diferente do selecionado;
- perda silenciosa de arquivos;
- crash durante operação destrutiva sem confirmação do estado final.

---

# 26. Navegação por álbuns

A navegação por álbum deve usar exclusivamente metadados do MediaStore já disponíveis no índice privado. Ela não autoriza varredura arbitrária do filesystem, acesso a diretórios fora do escopo concedido ou qualquer escrita na biblioteca. Filtrar, pesquisar, agrupar, selecionar e visualizar um álbum são operações somente leitura.

---

# 27. Pipeline obrigatório para operações de mídia

Desde a rodada de operações de 2026-08-10, toda alteração passa por `MediaOperationCoordinator` e `OperationValidator`. Activity, ViewModel e Composables somente emitem pedidos; eles não chamam `insert`, `update`, `delete`, trash ou streams diretamente.

O fluxo obrigatório é: pedido da UI, revalidação em lote no MediaStore, confirmação interna do LINZ, consentimento oficial do Android quando exigido, operação fora da main thread, verificação do resultado, sincronização MediaStore/Room e atualização da UI. O snapshot leve do Room inclui `DATE_MODIFIED` exclusivamente para que essa comparação de segurança não dependa de uma Entity completa.

A revalidação compara URI, ID, tipo, nome, MIME, tamanho, data de modificação, caminho relativo e estado ativo/lixeira. Item ausente ou divergente é rejeitado como inexistente ou desatualizado. Room nunca autoriza uma operação: ele continua sendo índice/cache e o MediaStore continua sendo a autoridade.

# 28. Confirmações e segurança da sessão

`SessionSafetyManager` existe apenas em memória do processo. A opção “Não perguntar novamente nesta sessão” pode suprimir somente a confirmação interna de lixeira, mover ou copiar. Ela é apagada quando o processo termina, nunca suprime a UI obrigatória do Android e nunca se aplica à exclusão permanente.

Exclusão permanente sempre usa confirmação interna reforçada, informa quantidade, tamanho decimal, origem comum e que não existe Desfazer. Lixeira e restauração usam `MediaStore.createTrashRequest`; exclusão definitiva usa `MediaStore.createDeleteRequest`; renomear e mover usam `MediaStore.createWriteRequest`. Não há permissão de gerenciamento amplo de armazenamento.

# 29. Renomear, mover e copiar

Renomear é individual, preserva a extensão quando ela não é informada, rejeita nome vazio, caracteres inválidos e conflito. Mover aceita somente caminhos relativos existentes e validados, rejeita destinos protegidos e não sobrescreve conflito.

Copiar cria um registro MediaStore pendente (`IS_PENDING=1`), copia em buffer fora da main thread, verifica nome, MIME e tamanho e somente então publica (`IS_PENDING=0`). Em falha, somente o URI incompleto criado pelo próprio LINZ é removido. A origem nunca é apagada ou modificada. A checagem de espaço é conservadora e não promete precisão absoluta.

# 30. Lotes, falhas parciais e verificação

Pedidos oficiais de consentimento são divididos em lotes de até 100 URIs e cópias em grupos controlados de 16. Resultados são mantidos item a item: sucessos não são apresentados como revertidos quando outros itens falham. Cancelamento marca apenas o restante não executado. Após qualquer resultado, inclusive parcial, o índice é sincronizado.

O Desfazer da lixeira é uma restauração real: usa o estado retornado e novamente revalida o item como estando na lixeira antes de solicitar `createTrashRequest(..., false)`. Não existe Undo para exclusão permanente, mover, copiar ou renomear.

# 31. Dataset destrutivo de validação

Os testes físicos desta rodada usaram exclusivamente PNGs de 1 × 1, 67 B, criados e nomeados para descarte em `Pictures/LINZ_TEST/` e `Pictures/LINZ_TEST_DEST/`. Foram validados copiar, renomear, mover, lixeira, restauração e exclusão permanente no Moto G 5G Plus/API 30. O conteúdo pessoal existente não foi selecionado nem modificado. Uma cópia de teste renomeada permanece na lixeira do Android como artefato descartável documentado; o LINZ não executará limpeza silenciosa.
