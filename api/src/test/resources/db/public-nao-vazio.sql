-- Imita o Supabase: o schema public já vem com objetos (a opção de RLS automático cria uma
-- função e um gatilho de eventos ali). O Flyway não pode depender de um public vazio.
CREATE FUNCTION public.objeto_do_provedor() RETURNS integer LANGUAGE sql AS 'SELECT 1';
