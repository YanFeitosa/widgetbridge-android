# WidgetBridge Android

Um piloto para criar e atualizar um card na tela inicial do Android a partir de um chat. Tu instalas o app uma vez. Depois, um assistente autorizado pode alterar o título, a segunda linha, o tema ou o modo visual sem gerar outro APK.

Cada instalação do Worker guarda um card privado. Se adicionares várias cópias do widget, elas mostram o mesmo card. Ao tocar, a versão pública abre o ChatGPT oficial, não uma conversa específica nem uma chamada. O app não acessa o Gmail nem tua conta ChatGPT.

## Instalar com o ChatGPT

1. No Android 8 ou mais recente, [baixa o APK deste repositório](dist/WidgetBridge-Android.apk) e instala. Se o GitHub mostrar a página do arquivo, usa **Download raw file**. Confere a origem; não instala cópias enviadas por outras pessoas. Se o Android pedir autorização para instalar desta origem, podes desativá-la após instalar.
   O [checksum SHA-256](dist/SHA256SUMS.txt) permite conferir o arquivo baixado.
2. No app **WidgetBridge**, toca no link **Copiar instruções para colar no ChatGPT**, ou copia o texto de [PROMPT.md](PROMPT.md). Cola em um chat privado. O texto é público e não inclui o código de pareamento. Colar a mensagem não instala uma skill automaticamente. O ChatGPT pode seguir o guia se tiver terminal ou conector com acesso à tua conta Cloudflare; sem esses recursos, ele orienta a instalação manual.
3. Usa um Worker e um banco D1 dedicados na **tua conta Cloudflare**. Se o assistente for executar, ele deve confirmar a conta e explicar o que vai criar. Entra na conta quando necessário, sem colar senha ou token de administrador no chat. O passo a passo abaixo é o mesmo para uma instalação assistida e uma manual.
4. Depois que o serviço passar no teste, cola o código privado de leitura **no app**, toca em **Conectar** e aceita o pedido do Android para adicionar o widget. Se não aparecer o pedido, segura uma área vazia na tela inicial, abre **Widgets** e procura **WidgetBridge**. Instalação e adição não podem ser aprovadas pelo assistente.
5. Gera um card fictício e abre o WidgetBridge para atualizar. Testa uma segunda alteração, como trocar o prazo. Não baixa outro APK para isso. O Android escolhe quando atualizar em segundo plano, então não contes com o widget como alerta instantâneo. Uma gravação no servidor não confirma que o aparelho já recebeu.
6. O botão vira **Desconectar** depois da conexão. Ele limpa o card deste aparelho. Não apaga teu Worker nem revoga o acesso na nuvem; para isso, vê a seção de encerramento.

Se teu agente aceita skills em arquivos, usa o [SKILL.md](skills/widgetbridge-android/SKILL.md) junto com este README na mesma versão. O guia em [PROMPT.md](PROMPT.md) é a alternativa para uma conversa comum.

## Como funciona

`Assistente ou terminal autorizado → PUT autenticado → Worker/D1 → GET autenticado do Android → widget`

O APK público não contém endereço de uma instalação privada nem chaves. O token **admin** escreve e lê; o token **device** só lê. Usa valores distintos, aleatórios e privados de 64 caracteres hexadecimais minúsculos. O Worker guarda os resumos SHA-256 dos dois, não os valores originais. O Android protege o token de leitura com o Keystore. Os dados do card ficam no D1 e no aparelho; qualquer pessoa que vê tua tela inicial pode lê-los.

## Configurar o Worker na tua conta

Pré-requisitos: conta com Workers/D1 e subdomínio `workers.dev`, Node.js 22+, OpenSSL, `curl` e Bash (no Windows, pode ser WSL). Usa [Wrangler oficial](https://developers.cloudflare.com/workers/wrangler/), verifica [as cotas do Workers](https://developers.cloudflare.com/workers/platform/pricing/) e [do D1](https://developers.cloudflare.com/d1/platform/pricing/) e não habilita cobrança para este piloto. Não sobrescreve recursos que já existam.

Baixa os arquivos deste repositório, abre o terminal no diretório `worker/` e executa:

```sh
node --test test/worker.test.mjs
npx wrangler@4 login
npx wrangler@4 whoami
cp wrangler.toml.example wrangler.toml
npx wrangler@4 d1 create widgetbridge-android
```

Confere em `whoami` se a conta é a correta. Se o nome do banco ou Worker já existe, escolhe outro. Em `wrangler.toml`, substitui o UUID zerado pelo `database_id` retornado. Se mudaste os nomes, ajusta `database_name` (D1) e `name` (Worker). Mantém o binding `WIDGET_DB` e o diretório `migrations`. Não publiques tua configuração local.

```sh
npx wrangler@4 d1 migrations apply WIDGET_DB --remote
npx wrangler@4 deploy
```

Anota a URL HTTPS de saída, terminando em `/v1/widget`. Antes dos segredos, o Worker não aceita nenhuma credencial.

### Criar as duas credenciais

No mesmo terminal, sem `set -x`, roda:

```sh
umask 077
WB_DIR="$(mktemp -d "$HOME/.widgetbridge.XXXXXXXX")"
for role in admin device; do
  openssl rand -hex 32 > "$WB_DIR/$role.token"
  printf 'Authorization: Bearer %s\n' "$(cat "$WB_DIR/$role.token")" > "$WB_DIR/$role.header"
  printf %s "$(cat "$WB_DIR/$role.token")" | openssl dgst -sha256 -r | cut -d' ' -f1 > "$WB_DIR/$role.sha256"
done
npx wrangler@4 secret put ADMIN_SHA256 < "$WB_DIR/admin.sha256"
npx wrangler@4 secret put DEVICE_SHA256 < "$WB_DIR/device.sha256"
```

Guarda a pasta `WB_DIR` fora do projeto. Não publica arquivos `.token`, `.header` ou digests. Um assistente autorizado consegue executar esse passo sem imprimir segredos. Não cole credenciais administrativas no chat, nem em URLs.

### Verificar a conexão e criar o card fictício

Substitui a URL de exemplo pela de teu Worker, em HTTPS e sem redirecionamento. Os dois primeiros comandos devem devolver **401**. Os dois últimos devem devolver os mesmos valores de revisão, título e prazo.

```sh
WB_URL='https://seu-worker.seu-subdominio.workers.dev/v1/widget'
curl -sS -o /dev/null -w '%{http_code}\n' "$WB_URL"
curl -sS -o /dev/null -w '%{http_code}\n' --header @"$WB_DIR/device.header" \
  --request PUT --header 'Content-Type: application/json' \
  --data '{"title":"Teste","subtitle":"","style":"dark","variant":"card"}' "$WB_URL"
curl --fail-with-body -sS --header @"$WB_DIR/admin.header" \
  --request PUT --header 'Content-Type: application/json' \
  --data '{"title":"Entrevista (teste)","subtitle":"Até seg., 18h","style":"dark","variant":"card"}' "$WB_URL"
curl --fail-with-body -sS --header @"$WB_DIR/device.header" "$WB_URL"
```

Em teu **terminal privado**, obtém o código para colar só no app:

```sh
printf 'jackwidgets:v1:%s|%s\n' "$WB_URL" "$(cat "$WB_DIR/device.token")"
```

O formato inclui a URL HTTPS exata `/v1/widget` de um Worker teu em `workers.dev`, seguida da credencial de leitura. Não é um link clicável nem deve ser colado no chat. Para o segundo teste, repete apenas o PUT administrativo trocando o subtítulo, verifica com GET e abre o app para confirmar no Android.

## Contrato do card

- **GET** `/v1/widget`: leitura com token de aparelho ou de administração. Resposta: `{version,title,subtitle,style,variant}`. Revisão `0` indica que ainda não há card gravado.
- **PUT** `/v1/widget`: só administração. Envia exatamente `title` (1–42 caracteres), `subtitle` (0–90), `style` (`dark` ou `light`) e `variant` (`card` ou `avatar`). A revisão é definida pelo servidor; não envia `version` no PUT.
- O app renderiza texto simples. Não executa HTML, JavaScript, URLs vindas do card ou código gerado pelo assistente. Para mudanças parciais, lê a versão atual antes de editar e preserva os campos não pedidos.

## Diagnóstico e encerramento

- **O chat não tem terminal ou conector:** segue os comandos manualmente. Não trate uma sugestão de comando como evidência de que foi executado.
- **401 ao conectar:** confere se o código foi copiado por inteiro e usa o token de leitura. Confere o digest de `DEVICE_SHA256`, sem incluir a quebra de linha do arquivo no hash. Não usa o token admin no celular.
- **503:** confere se a migration foi aplicada ao D1 remoto que está no binding `WIDGET_DB`. Não desativa a autenticação para testar.
- **Texto não aparece:** dá dois espaços de largura ao widget e abre o app para atualizar. Confere a revisão GET e o texto mostrado no Android.
- **Revogar ou encerrar:** desconectar só limpa este aparelho. Para revogar a credencial, gera outro token de leitura e substitui `DEVICE_SHA256`; depois reconecta os aparelhos permitidos. Para encerrar, apaga apenas o Worker e D1 dedicados após verificar dependências.

## Desenvolver e testar

- Android: JDK 17+, Android Platform 35, Build Tools 35.0.0, Bash e `zip`. Exporta `ANDROID_HOME`, `WIDGETBRIDGE_KEYSTORE` (arquivo de assinatura fora do projeto), `WIDGETBRIDGE_STORE_PASS` e, se necessário, `WIDGETBRIDGE_KEY_ALIAS` (padrão `widgetbridge`). Executa `android/build.sh`. Atualizações precisam da mesma assinatura. Não compartilha teu keystore.
- Pareamento Android: `bash android/test-pairing.sh` testa o formato do código e a rejeição de esquemas e destinos inválidos.
- Worker: `cd worker && node --test test/worker.test.mjs`. Os testes usam SQLite local para validar que só o admin altera o estado. Ainda é necessário testar a implantação na tua conta e a instalação no teu celular.
- Este app é um piloto pessoal, não um serviço multiusuário. Não guarda APIs de terceiros nem compartilhamentos de credenciais no card. O toque abre o ChatGPT oficial sem mudar seu ícone ou configurações.
