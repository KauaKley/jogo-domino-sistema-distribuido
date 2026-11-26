# Dominó em Duplas

Projeto acadêmico de Sistemas Distribuídos. O jogo reúne quatro jogadores em duas duplas. Cada jogador entra pelo navegador com seu nome e o código da sala.

## Como funciona

- A interface usa HTML, CSS e JavaScript.
- Um gateway Node.js recebe as ações do navegador por HTTP e as encaminha ao backend Java via gRPC.
- O servidor Java valida as jogadas, controla os turnos e calcula o placar.
- O servidor principal replica o estado da partida para um servidor reserva, que pode assumir se o principal cair.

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
docker exec domino sh -c 'kill $(pgrep -f "br.edu.domino.Servidor principal")'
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

## Como jogar

1. Digite seu nome e crie uma sala.
2. Compartilhe o código ou o link com os outros três jogadores.
3. Quando todos entrarem, cada jogador deve clicar em **Estou pronto**.
4. Quem tiver a bucha `[1|1]` começa a primeira rodada. Vence a dupla que chegar a três pontos.

## Como testar o jogo

1. Para testar sozinho, abra quatro abas no mesmo navegador e entre com um nome diferente em cada uma. 
2. Para jogar com outros dispositivos no mesmo Wi-Fi, use o endereço de rede exibido no terminal do Node.js. 
3. No GitHub Codespaces, encaminhe a porta `3000`, configure a visibilidade como **Public** e use o endereço HTTPS gerado para compartilhar a sala.
