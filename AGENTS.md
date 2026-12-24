# Regras para quem (ou qual IA) trabalhar neste projeto

Mod Fabric para Minecraft Java 26.4.1 (Java 25): um bot que busca o que o jogador pedir.
Comentários e mensagens em português.

## Fluxo
- Antes de começar: atualizar a `main` e ler o ROADMAP.md.
- Uma tarefa por branch (`claude/...` ou `chatgpt/...`). Duas IAs não editam a mesma tarefa ao mesmo tempo. Marque o responsável no ROADMAP.md.
- Depois de concluir a tarefa, envie a branch e espere o GitHub Actions validar exatamente o commit que será integrado.
- Com o Actions aprovado, integre diretamente na `main` somente se as proteções do GitHub permitirem. Não contorne proteções nem force push.
- Abra um pull request quando o usuário pedir revisão, quando a política do repositório exigir ou quando a integração direta não estiver disponível. Nesse caso, deixe o PR para revisão.
- Nunca integre na `main` com compilação ou testes pendentes ou falhando.
