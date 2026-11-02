# Mise en ligne du module SaaS 1 (socle multi-entreprise) — procédure « base neuve »

> À lire **avant** de fusionner la PR `feature/saas-socle-donnees` dans `main`.
> Cette version ne migre pas les données : les données actuelles sont des données de test, **elles seront effacées**.
> L'application recrée elle-même un schéma propre au démarrage.

## Ce qui change
- Toutes les données (employés, pointages, congés, jours fériés, horaires…) appartiennent désormais à une **entreprise**.
- Au premier démarrage sur une base vide, l'application crée automatiquement :
  1. l'entreprise historique (code `NCL`, nom « PresenceNCL », fuseau `Africa/Douala`, tolérance 0 min) ;
  2. les 7 horaires par défaut, les jours fériés officiels du Cameroun (année en cours et suivante) ;
  3. le compte administrateur (`APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD`) et le compte borne
     (`APP_BORNE_EMAIL` / `APP_BORNE_PASSWORD`), lus dans les variables d'environnement Render.
- **Sécurité** : si la base contient encore l'ancienne version (table `utilisateur` sans colonne `entreprise_id`),
  l'application **refuse de démarrer** avec le message :
  « Base de l'ancienne version mono-entreprise détectée : videz la base (voir LISEZMOI) avant de déployer cette version ».
  Rien n'est modifié dans la base dans ce cas.

## Vue d'ensemble (dans cet ordre, sans pause entre les étapes 3 et 4)
1. (facultatif) garder une copie des données de test ;
2. fusionner la PR : la nouvelle version est **bloquée** par la garde, l'ancienne reste en ligne (c'est voulu) ;
3. vider la base ;
4. relancer le déploiement à la main : la nouvelle version démarre sur la base vide ;
5. contrôler que les tables ne sont pas exposées ;
6. se reconnecter.

⏰ **Choisir le moment** : entre l'étape 3 et l'étape 4 (quelques minutes), l'ancienne version encore en ligne travaille
sur une base vide et renverra des erreurs. Faites l'opération **hors des heures de pointage** : le soir après 19 h
ou le dimanche.

## Étape 1 — (facultatif) garder une copie des données de test
Supabase → *Table Editor* → pour chaque table utile (ex. `utilisateur`) → *Export* → *CSV*.
Ces fichiers ne seront pas réimportés : c'est seulement une archive.

## Étape 2 — fusionner la PR (le déploiement va échouer : c'est attendu)
1. Fusionner la PR dans `main`. La CI GitHub lance les tests puis déclenche le déploiement Render.
2. La **nouvelle** version démarre sur l'**ancienne** base : la garde la bloque, le déploiement échoue, et Render
   garde normalement l'**ancienne** version en ligne. Les utilisateurs ne voient rien.
3. Vérifier dans Render → le service → *Events* / *Logs* que l'échec vient bien de la garde, avec le message
   « Base de l'ancienne version mono-entreprise détectée : videz la base (voir LISEZMOI) avant de déployer cette version ».
   Si le message est différent, **s'arrêter** et demander de l'aide avant de vider la base.

## Étape 3 — vider la base (DÉFINITIF)
⚠️ **Irréversible** : toutes les données des tables concernées sont supprimées. Faites cette étape juste après
l'étape 2, et enchaînez immédiatement avec l'étape 4.

### 3a. Vérifier ce qu'il y a dans la base
Supabase → *SQL Editor* → nouvelle requête → coller puis *Run* :
```sql
select 'table' as type, table_name as nom
  from information_schema.tables where table_schema = 'public' and table_type = 'BASE TABLE'
union all
select 'vue', table_name from information_schema.views where table_schema = 'public'
union all
select 'fonction', routine_name from information_schema.routines where routine_schema = 'public'
union all
select 'extension', e.extname
  from pg_extension e join pg_namespace n on n.oid = e.extnamespace where n.nspname = 'public'
order by 1, 2;
```
Résultat attendu (uniquement PresenceNCL) : **10 lignes de type `table`** et rien d'autre :
`convocation`, `correction_pointage`, `horaire_jour`, `jour_ferie`, `journal_audit`, `parametres_entreprise`,
`periode_absence`, `pointage`, `refresh_token`, `utilisateur`.
- Exactement ce résultat (aucune autre table, aucune vue, aucune fonction, aucune extension) → étape **3b**.
- Le moindre élément en plus (autre table, vue, fonction ou extension) → étape **3c** uniquement.

### 3b. Seulement si TOUT appartient à PresenceNCL : réinitialiser le schéma `public` (recommandé)
```sql
drop schema public cascade;
create schema public;
grant usage on schema public to postgres, anon, authenticated, service_role;
grant all on schema public to postgres;
```
| Ligne | Effet |
|---|---|
| `drop schema public cascade;` | Supprime le schéma `public` **et tout ce qu'il contient** (tables, données, séquences, vues, fonctions, extensions installées dans `public`). C'est la ligne définitive. |
| `create schema public;` | Recrée un schéma `public` vide (propriétaire : `postgres`, l'utilisateur de l'éditeur SQL et de l'application). |
| `grant usage … to postgres, anon, authenticated, service_role;` | Redonne aux rôles standard de Supabase le droit de « voir » le schéma, comme à l'origine. Aucun accès aux tables n'est accordé. |
| `grant all on schema public to postgres;` | L'application (connectée en `postgres`) peut créer ses tables au démarrage. |

> Si la première ligne échoue avec une erreur du type « must be owner of schema public », **rien n'a été effacé**
> (la commande est refusée en entier) : utilisez alors le chemin **3c** à la place.

On ne donne volontairement **pas** le droit `create` aux rôles `anon` / `authenticated` (rôles de l'API publique Supabase) :
ils n'en ont pas besoin. Bonus : les réglages « droits automatiques » de Supabase propres au schéma `public` disparaissent
avec lui ; en principe, les nouvelles tables ne sont donc plus accordées à ces rôles ni exposées par l'API de données
Supabase. Le contrôle de l'étape 5 le vérifie.

Passer ensuite directement à l'étape 4.

### 3c. Si la liste contient AUTRE CHOSE (table, vue, fonction ou extension d'une autre application, n8n…) : supprimer seulement les tables de PresenceNCL
```sql
drop table if exists convocation, correction_pointage, horaire_jour, jour_ferie, journal_audit,
  parametres_entreprise, periode_absence, pointage, refresh_token, utilisateur cascade;
```
Les autres tables, vues, fonctions et extensions ne sont pas touchées.

**Toujours dans le chemin 3c, AVANT l'étape 4** : coller aussi ces 3 lignes (même éditeur SQL) — *bloc A* :
```sql
alter default privileges for role postgres in schema public revoke all on tables from anon, authenticated;
alter default privileges for role postgres in schema public revoke all on sequences from anon, authenticated;
alter default privileges for role postgres in schema public revoke all on functions from anon, authenticated;
```
Pourquoi : par défaut, Supabase donne automatiquement aux rôles de son API publique (`anon` = visiteur non connecté,
`authenticated` = utilisateur Supabase connecté) l'accès à toute nouvelle table créée par `postgres`. Les tables que
l'application va recréer seraient alors lisibles depuis l'API de données Supabase. Ces lignes suppriment ce cadeau
automatique pour les futures tables, séquences et fonctions. Elles ne touchent pas aux objets des autres applications
déjà en place. (Dans le chemin 3b, ce n'est en principe pas nécessaire : ces réglages disparaissent avec le schéma.)

**Toujours dans le chemin 3c, APRÈS l'étape 4** (nouvelle version démarrée) — *bloc B* :
```sql
revoke all on all tables in schema public from anon, authenticated;
revoke all on all sequences in schema public from anon, authenticated;
```
Pourquoi : retire les droits déjà présents sur les tables et séquences existantes. ⚠️ Ces deux lignes s'appliquent à
**tout** le schéma `public`, donc aussi aux tables des autres applications : si l'une d'elles est lue via l'API
Supabase (`anon` / `authenticated`), vérifiez d'abord avec son propriétaire.

## Étape 4 — relancer le déploiement (aussitôt après l'étape 3)
Render → le service → **« Manual Deploy »** → **« Deploy latest commit »**.
La nouvelle version démarre sur la base vide et crée les tables, l'entreprise `NCL`, les horaires, les jours fériés,
l'admin et la borne. Vérifier dans *Events* / *Logs* que le déploiement réussit (service « Live »).

**Secours** — si le déploiement échoue encore avec « Base de l'ancienne version mono-entreprise détectée » : l'ancienne
version a redémarré entre l'étape 3 et l'étape 4 (par exemple au réveil après une mise en veille) et a recréé ses
tables. Refaire l'étape 3 (3a puis 3b ou 3c), puis de nouveau *Manual Deploy* → *Deploy latest commit*, sans attendre.

Si le démarrage échoue avec « Plusieurs entreprises détectées » : la base contient plus d'une entreprise, ce que
cette version refuse tant que le module 2 n'est pas livré. Repartir d'une base vide (étape 3).

## Étape 5 — contrôler que les tables et séquences ne sont pas exposées (chemins 3b ET 3c)
Après le premier démarrage réussi, dans l'éditeur SQL Supabase, lancer ces deux contrôles :
```sql
-- droits sur les tables
select grantee, table_name, privilege_type
from information_schema.role_table_grants
where table_schema = 'public' and grantee in ('anon', 'authenticated');

-- droits sur les séquences (compteurs utilisés par certaines tables)
select grantee, object_name, object_type, privilege_type
from information_schema.role_usage_grants
where object_schema = 'public' and grantee in ('anon', 'authenticated');
```
Résultat attendu : **0 ligne** pour chacun (aucun droit pour les rôles de l'API publique).

Si des lignes apparaissent (que vous soyez passé par 3b ou par 3c) : appliquer les **deux** blocs de l'étape 3c —
d'abord le *bloc A* (`alter default privileges … revoke` pour tables, sequences et functions), puis le *bloc B*
(`revoke all on all tables …` et `revoke all on all sequences …`) — puis relancer les deux contrôles.
L'avertissement du bloc B sur les autres applications s'applique aussi ici.

Enfin, ouvrir le **Security Advisor** de Supabase (menu *Advisors* → *Security Advisor*) et lire les alertes :
il signale notamment les tables exposées par l'API sans protection.

## Étape 6 — se reconnecter
- **Admin (web)** : se connecter avec `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD` ; le changement de mot de passe est exigé.
  Recréer ensuite les comptes employés (ils ont été effacés avec la base).
- **Tablette borne** : se reconnecter avec `APP_BORNE_EMAIL` / `APP_BORNE_PASSWORD`.
- **APK employés** : les anciennes sessions sont refusées ; chaque employé se reconnecte avec le compte recréé par l'admin
  (son téléphone est de nouveau associé à la première connexion). Le code entreprise n'est **pas encore demandé**.
- Limite provisoire (corrigée au module 2) : si un même e-mail ou matricule existe dans deux entreprises, la connexion
  est refusée. Avec une seule entreprise, cela ne peut pas arriver.

## Étape 7 — (facultatif) variable Render
`APP_ENTREPRISE_CODE=NCL` peut être ajoutée dans Render → *Environment*. Sans elle, la valeur par défaut est `NCL`.
Ce n'est pas un secret. Ne la changez pas après le premier démarrage : avec un autre code, l'application ne trouverait
plus l'entreprise historique et n'initialiserait plus rien (message dans les journaux).
