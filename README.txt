GODSMC MENU - projeto-fonte v1.0

Funções incluídas:
- Bússola "Menu GODSMC" entregue ao entrar.
- Menu com Arena PvP, marcar home, ir para home, jogadores e lobby.
- Pedidos de teleporte com consentimento (/tpaccept e /tpdeny).
- Sem loja e sem kits.

IMPORTANTE:
Este ZIP contém o CÓDIGO-FONTE, não um .jar pronto. Não instale o ZIP na pasta plugins.
O projeto foi preparado para Paper API 1.21.4 e Java 21. Para gerar o .jar:
1. Em um computador com Java 21+ e Maven, abra a pasta GODSMC-Menu.
2. Execute: mvn package
3. O arquivo será criado em target/godsmc-menu-1.0.0.jar
4. Envie esse .jar para a pasta plugins do servidor Paper e reinicie.

Configuração dentro do jogo (como OP):
/godsmc setlobby  - grava o local atual como lobby
/godsmc setpvp    - grava o local atual como arena PvP

Compatibilidade:
- Requer servidor Paper (Java Edition).
- Para jogadores Bedrock, o servidor também precisa de Geyser; Floodgate é recomendado.
- O menu deve ser testado no Bedrock, pois inventários podem ter diferenças de interação.
- A versão exata do servidor precisa ser confirmada antes de usar em produção.


BUILD PELO CELULAR (GitHub Actions):
1. Crie uma conta gratuita no GitHub e um repositório novo.
2. Envie TODOS os arquivos desta pasta para o repositório (incluindo .github).
3. Abra a aba Actions e execute "Build GODSMC Menu" se não iniciar automaticamente.
4. Quando terminar com sucesso, abra a execução e baixe o artefato GODSMC-Menu-JAR.
5. Dentro do ZIP do artefato estará o arquivo .jar para colocar na pasta plugins do servidor.
