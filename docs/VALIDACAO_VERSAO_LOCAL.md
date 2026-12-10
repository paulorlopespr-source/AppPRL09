# Validação da versão pessoal do FitPr09

## Sem serviço pago

- Treino, agenda, histórico, criação de fichas, orientação do Coach e estimativas locais não exigem conta de nuvem.
- O Health Connect é opcional: dados vêm de fontes disponíveis no aparelho; cada permissão é concedida pelo usuário. Um treino sincronizado é mostrado com seu aplicativo de origem, sem prometer transmissão ao vivo ou GPS do relógio.
- GPS do treino ao ar livre usa o telefone. A versão pessoal desenha o traçado GPS no aparelho, sem mapa de ruas e sem consultar Google Maps; não exige chave nem cobrança para gravar ou ver o traçado.
- A inscrição inicial na Play Console é separada do Health Connect. Nenhuma conta, serviço pago ou publicação é feita aqui.

## Validação antes de distribuir

1. Compile e teste a mesma revisão do Git no Android. Exercite treino personalizado, entrada sem avaliação obrigatória, histórico, agenda, backup/restauração e favoritos.
2. Teste a atualização sobre uma instalação antiga de teste, que já tenha treino concluído, agenda manual e dados do ciclo retirado. Não teste restauração diretamente sobre os dados reais sem cópia.
3. Instale em um telefone compatível com Health Connect; libere só algumas métricas, revogue uma e confirme que as demais continuam funcionando. Sincronize um treino do app do relógio e confira origem/duração; reexporte uma sessão nova duas vezes e confira um registro por tipo. Não conte registros legados sem identificador como teste de idempotência de dados novos.
4. Para um AAB de produção, use a chave de upload correspondente ao app no Play Console e mantenha credenciais fora do repositório e do chat. O projeto lê KEYSTORE_PATH, STORE_PASSWORD, KEY_ALIAS e KEY_PASSWORD. Com SDK/Gradle configurados, rode `gradle bundleRelease` e verifique o AAB com `jarsigner -verify`. Confira identificador, versionCode inédito, assinatura e compatibilidade com páginas de 16 KB se existirem bibliotecas nativas. APK de debug não libera esse passo.
5. Preencha Segurança dos dados e a declaração de apps de saúde conforme a versão final. Disponibilize a política de privacidade no app e em URL pública. Depois passe pelo teste interno e, se a conta for elegível/exigir, pelo teste fechado antes de publicar.

Referências oficiais: [Health Connect](https://developer.android.com/health-and-fitness/health-connect), [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756), [Apps de saúde](https://support.google.com/googleplay/android-developer/answer/13996367), [Páginas de 16 KB](https://developer.android.com/guide/practices/page-sizes).
