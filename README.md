# Mesa de Dominó

Projeto acadêmico de Sistemas Distribuídos. Jogue pelo navegador em uma sala com outras pessoas ou preencha os lugares restantes com máquinas no modo solo.

## Como funciona

- A interface usa HTML, CSS e JavaScript.
- Um gateway Node.js recebe as ações do navegador por HTTP e as encaminha ao backend Java via gRPC.
- O servidor Java valida as jogadas, controla os turnos e calcula o placar.
- O servidor principal replica o estado da partida para um servidor reserva, que pode assumir se o principal cair.

## Arquitetura do backend Java

- [Domínio](backend/src/main/java/br/edu/domino/dominio) reúne as peças, os jogadores, a mesa e as regras de distribuição, turnos e pontuação.
- [Aplicação](backend/src/main/java/br/edu/domino/aplicacao) recebe comandos, coordena salas e partidas e prepara a visão que cada jogador pode consultar.
- [Infraestrutura](backend/src/main/java/br/edu/domino/infraestrutura) adapta os pedidos gRPC, serializa as respostas e replica o estado para o servidor reserva.

A infraestrutura chama a aplicação, que usa o domínio. As duas camadas internas usam tipos Java e independem de gRPC e Gson.

## Requisitos

Para hospedagem no Render, veja a seção Docker e Render abaixo.

- Java 17 ou superior
- Maven 3.9 ou superior
- Node.js 20 ou superior e npm

## Docker e Render

O Dockerfile compila e testa o backend com Java 17, instala as dependências
Node.js e executa o principal, o reserva e o gateway no mesmo contêiner.
Os servidores Java usam as portas internas 50051 e 50052. O gateway atende
na porta definida por `PORT`, com padrão 3000.

Para testar em uma máquina com Docker em execução:

```sh
docker build -t domino .
docker run --rm --name domino -p 3000:3000 --memory=512m domino
```

Abra `http://localhost:3000`. Após criar uma sala e realizar jogadas, é possível
testar a falha do principal localmente com:

```sh
docker exec domino sh -c 'kill $(pgrep -f "br.edu.domino.infraestrutura.Servidor principal")'
docker logs -f domino
```

O script mantém o Node.js e o reserva em execução após a queda do principal.
Para reiniciar os três processos, reinicie o contêiner. As salas ficam em memória
e são perdidas quando os dois processos Java encerram.

No Render, crie um Web Service a partir deste repositório e configure:

- Language como Docker.
- Branch como main.
- Root Directory vazio.
- Dockerfile Path como `./Dockerfile`.
- Compute como Free.

O Render fornece o endereço HTTPS para abrir o jogo e copiar os convites.
O plano gratuito pode suspender o contêiner por inatividade. Ao voltar, será
necessário criar novas salas. O limite de 512 MB precisa ser validado com
uma partida de quatro jogadores. Cada JVM tem heap limitado a 96 MB e o
Node.js a 64 MB, mas os processos também consomem memória fora desses heaps.
O teste por `docker exec` requer acesso ao Docker e pode ser realizado localmente
ou em um Codespace com Docker disponível.

## Como rodar

Na pasta `backend`, compile o projeto:

```sh
mvn clean package
```

Ainda na pasta `backend`, inicie o servidor **reserva**:

```sh
mvn exec:java '-Dexec.args=reserva 50052 localhost:50051'
```

Em outro terminal, na mesma pasta, inicie o servidor **principal**:

```sh
mvn exec:java '-Dexec.args=principal 50051 localhost:50052'
```

Em um terceiro terminal, na pasta `frontend`, inicie a interface:

```sh
npm install
npm start
```

Abra o link disponibilizado no terminal da sua escolha no navegador.

### Compilação isolada no PowerShell

Se o Java informar que JogoGrpc, Pedido ou PulsoPedido estão ausentes mesmo após gerar o Protobuf, use o perfil terminal. Ele grava os arquivos gerados e compilados em backend/target-terminal. Use o mesmo perfil nos três comandos do backend:

~~~powershell
mvn -Pterminal clean package
mvn -Pterminal exec:java '-Dexec.args=reserva 50052 localhost:50051'
mvn -Pterminal exec:java '-Dexec.args=principal 50051 localhost:50052'
~~~

Inicie cada servidor em um terminal separado depois que a compilação terminar. Para o frontend, use npm start normalmente.

## Como jogar

1. Informe seu nome na tela de entrada. Depois, selecione **Duplas**, **Solo**, **Duelo** ou **Trio**. No solo, escolha duplas, duelo ou trio. Use **Ver regras** para consultar o resumo do modo escolhido.
2. No duelo e no trio, marque **Jogar com cava** para que cada pessoa receba sete peças e possa comprar uma única peça no próprio turno quando estiver sem encaixe. Se a peça comprada não encaixar, a vez passa automaticamente. Sem cava, o duelo usa 14 peças por pessoa e o trio usa nove por pessoa, com uma peça fora da rodada.
3. Comece uma partida solo, crie uma sala para compartilhar ou informe o código de uma sala existente. Nas salas multiplayer, cada pessoa deve clicar em **Estou pronto**.
4. Selecione uma peça e clique em uma das posições destacadas na mesa. Todos os formatos seguem a mesma pontuação. Batida comum vale um ponto, buchada e lasquinê valem dois, e preso e jogo fechado valem três. Quem chega a três pontos vence na hora. A partida segue pelo número de rodadas necessário até que alguém alcance essa pontuação.
5. Você tem dois minutos por turno. Depois do prazo, o jogo escolhe uma peça válida ao acaso. As máquinas esperam cinco segundos.
6. Ao terminar, use **Jogar de novo**. No solo a revanche começa na hora. Online, ela começa na mesma sala quando todos confirmam.

## Modo Resenha

A Resenha é exclusiva para salas online e pode ser jogada em duplas, duelo ou trio. Duelo e trio podem usar cava. Não há limite de buchas por mão. Quem tem [6|6] abre a primeira rodada com essa peça. Nas rodadas seguintes, o vencedor da rodada anterior abre com a maior bucha da nova mão. Se estiver sem bucha, pode abrir com qualquer peça. Cada jogador pode passar voluntariamente até duas vezes por rodada, mesmo se tiver encaixe.

Você pode jogar até dois gatos por rodada. Ao colocar uma peça sem encaixe, escolha qual metade fica na ponta. Se você não tiver encaixe, gato, compra ou passe disponíveis, o jogo passa a vez automaticamente. A mesa só fecha quando nenhum jogador ativo tem uma dessas opções. Os demais jogadores podem denunciar essa jogada até que outra peça seja colocada. Se a denúncia for confirmada, a peça volta para a mão e o autor assiste à próxima rodada sem jogar. Quando a jogada encerra a rodada, o jogo mantém a denúncia aberta por oito segundos antes de registrar o resultado.

## Como testar o jogo

1. Para testar em uma aba, use o modo solo. Para simular uma sala multiplayer, abra uma aba por pessoa e entre com nomes diferentes.
2. Para jogar com outros dispositivos no mesmo Wi-Fi, use o endereço de rede exibido no terminal do Node.js. 
3. No GitHub Codespaces, encaminhe a porta `3000`, configure a visibilidade como **Public** e use o endereço HTTPS gerado para compartilhar a sala.
