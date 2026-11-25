/*
 * The VTES card scripting language. See docs/dsl.md for the language and docs/design.md (Card scripting) for why.
 *
 * A file holds card declarations. A card is a list of members (what the card is and does); members can be grouped
 * into modes ([pre] / [PRE] / [REACTION] ...). Effects are blocks of statements: separate statements resolve in order,
 * `together { }` groups effects joined by "and" (ENGINE-CONV-002). Every primitive is a plain call checked against the
 * catalog, so new primitives need no grammar change.
 */
grammar Vtes;

file
    : cardDecl* EOF
    ;

cardDecl
    : 'card' INT STRING '{' member* '}'
    ;

member
    : 'tags' ident (',' ident)*                                                   # tagsMember
    | 'mode' BRACKET+ label=STRING? '{' member* '}'                               # modeMember
    | 'requires' expr                                                             # requiresMember
    | 'when' timing ('if' expr)?                                                  # whenMember
    | 'target' name=ident ':' type=ident ('in' zone=expr)? ('where' cond=expr)? SECRET?               # targetMember
    | 'cost' block                                                                # costMember
    | 'effect' block                                                              # effectMember
    | 'terms' block                                                               # termsMember
    | 'passes' block                                                              # passesMember
    | 'act' kind=ident dir=ident block?                                                    # actMember
    | 'replace' 'until' timing                                                    # replaceMember
    | 'limit' INT 'per' scope=ident ('per' subject=ident)? ('shared' shared=ident)?                    # limitMember
    | 'holding_limit' INT ('tag' tag=ident)?                                          # holdingLimitMember
    | 'static' ('during' timing)? ('if' expr)? block                              # staticMember
    | 'on' timing ('if' expr)? block                                              # triggerMember
    | 'ability' label=STRING? '{' member* '}'                                           # abilityMember
    | 'strike' label=STRING? '{' member* '}'                                            # strikeMember
    | 'range' ident                                                               # rangeMember
    | 'by' expr                                                                   # byMember
    | 'ruling' ref=STRING (':' note=STRING)?                                               # rulingMember
    | 'native' STRING                                                             # nativeMember
    ;

timing
    : ident ('(' args? ')')?
    ;

block
    : '{' stmt* '}'
    ;

stmt
    : call ';'?                                                                   # callStmt
    | 'together' block                                                            # togetherStmt
    | ifStmt                                                                      # ifStatement
    | 'choose' name=ident ':' type=ident ('in' zone=expr)? ('where' cond=expr)? ('by' who=expr)? block?   # chooseStmt
    | 'for' 'each' name=ident ':' type=ident ('in' zone=expr)? ('where' cond=expr)? block             # forEachStmt
    | 'let' ident '=' expr ';'?                                                   # letStmt
    | 'may' block                                                                 # mayStmt
    | 'either' block ('or' block)+                                                # eitherStmt
    | 'lasting' scope=ident block                                                       # lastingStmt
    | 'on' timing ('if' expr)? block                                              # onStmt
    | 'grant' label=STRING? '{' member* '}'                                             # grantStmt
    ;

ifStmt
    : 'if' expr then=block ('else' (otherwise=block | elseIf=ifStmt))?
    ;

call
    : ident '(' args? ')'
    ;

args
    : arg (',' arg)*
    ;

arg
    : (name=ident ':')? expr
    ;

expr
    : primary                                                   # primaryExpr
    | expr '.' name=ident (lp='(' args? ')')?                           # memberExpr
    | op=('-' | '+') expr                                       # signExpr
    | expr op=('*' | '/') expr                                  # mulExpr
    | expr op=('+' | '-') expr                                  # addExpr
    | expr op=('<' | '<=' | '>' | '>=' | '==' | '!=') expr      # cmpExpr
    | expr 'in' '{' expr (',' expr)* '}'                        # inExpr
    | 'not' expr                                                # notExpr
    | expr 'and' expr                                           # andExpr
    | expr 'or' expr                                            # orExpr
    ;

primary
    : INT                                                       # intLit
    | STRING                                                    # stringLit
    | ('true' | 'false')                                        # boolLit
    | BRACKET                                                   # bracketLit
    | '#' ident                                                 # tagLit
    | call                                                      # callLit
    | ident                                                     # nameLit
    | '(' expr ')'                                              # parenExpr
    ;

// Words that are keywords at the start of a member but also useful as names (properties, named arguments, scopes).
ident
    : ID
    | 'card' | 'target' | 'range' | 'tag' | 'cost' | 'effect' | 'limit' | 'strike' | 'ability' | 'act' | 'terms' | 'passes'
    | 'each' | 'shared' | 'per' | 'until' | 'during' | 'mode' | 'by' | 'tags' | 'native' | 'ruling' | 'replace'
    ;

SECRET  : 'hidden' ;
BRACKET : '[' [A-Za-z] [A-Za-z ]* ']' ;
INT     : [0-9]+ ;
STRING  : '"' (~["\\\r\n] | '\\' .)* '"' ;
ID      : [a-zA-Z_] [a-zA-Z_0-9]* ;

LINE_COMMENT  : '//' ~[\r\n]* -> skip ;
BLOCK_COMMENT : '/*' .*? '*/' -> skip ;
WS            : [ \t\r\n]+ -> skip ;
