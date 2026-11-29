# Checklist da 1.ª entrega — 30/11/2026 às 23h55 (S7-07)

Nome do zip: **`LP3_G3.zip`** (nome do grupo).

## Conteúdo do zip
| Item | Onde está / como gerar |
| --- | --- |
| Executável | `mvn clean javafx:jlink` → `target/app.zip` (ou `mvn clean package` + instruções de `javafx:run`). Pôr em `Executavel/`. |
| Código fonte + testes | `src/` |
| Scripts SQL | `DATABASE/` |
| Documentação Scrum | `SCRUM/` (planning e retrospective S1–S7 em PDF) |
| Modelo de domínio | `UML/Diagrama_modelo_dominio.png` |
| Diagrama de classes | `UML/Diagrama_Classes_1_Reservas_Quartos_Acessos.png` e `UML/Diagrama_Classes_2_Stock_Fornecedores.png` (fontes em `UML/fonte/`) |
| Diagrama de casos de uso | `UML/Diagrama_CasosUso.png` |
| Diagramas de sequência | `UML/Diagrama_Sequencia_Reservas_LP3...png` (geral) e `UML/Diagrama_Sequencia_Check_in_out...png` (detalhado) |
| Javadoc (código, testes e fonte) | `mvn javadoc:javadoc javadoc:test-javadoc` → `target/reports/apidocs` e `target/reports/testapidocs`; copiar para `Javadoc/` |
| Bibliotecas externas | `docs/Bibliotecas_Externas.md`, `docs/Biblioteca_JSON.md` |
| Ficheiros de teste XML/JSON/XSD | `XML/`, `JSON/` |

## NÃO pôr no zip
- `db.properties` (tem utilizador e palavra-passe reais da base de dados): usar `db.properties.exemplo`.
- `target/`, `.idea/`, `*.iml`, `.git/`.

## Antes de submeter
- [ ] `mvn clean test` passa (num computador sem rede ao ISEP também).
- [ ] Diagramas de casos de uso e de sequência revistos com o que a S7 mudou (JSON, picagem por perfil, baixa de stock no check-in).
- [ ] Javadoc gerado sem erros e com testes + código fonte.
- [ ] Zip descompactado e a aplicação arrancada do zero noutro computador (copiar `db.properties` à parte).
- [ ] Planning/retrospective da S7 no GitHub.
