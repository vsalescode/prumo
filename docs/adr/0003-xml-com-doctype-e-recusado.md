# XML com DOCTYPE é recusado

O pom.xml vem de quem usa a API, então o parser recusa qualquer documento com DOCTYPE e desliga entidades externas, XInclude e o acesso a DTD e schema externos. Recusar o DOCTYPE inteiro fecha XXE e a expansão de entidades em massa (billion laughs) sem depender de configurar cada recurso do parser. O Maven valida POMs por XSD, então nenhum pom.xml precisa de DOCTYPE para funcionar.
