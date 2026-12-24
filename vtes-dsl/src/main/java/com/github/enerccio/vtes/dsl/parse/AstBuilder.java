package com.github.enerccio.vtes.dsl.parse;

import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.grammar.VtesParser.*;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.TerminalNode;

import java.util.ArrayList;
import java.util.List;

/** Parse tree → {@link Ast}. Purely structural: no names are resolved here. */
final class AstBuilder {

    private final String file;
    private final String source;
    private final List<Diagnostic> diagnostics;

    /** @param diagnostics takes the numbers that are too large to be one */
    AstBuilder(String file, String source, List<Diagnostic> diagnostics) {
        this.file = file;
        this.source = source;
        this.diagnostics = diagnostics;
    }

    private int integer(TerminalNode n) {
        try {
            return Integer.parseInt(n.getText());
        } catch (NumberFormatException e) {
            String s = n.getText();
            diagnostics.add(Diagnostic.error(pos(n.getSymbol()), "the number " + (s.length() > 20 ? s.substring(0, 20) + "..." : s) + " is too large"));
            return 0;
        }
    }

    List<Ast.CardDecl> file(FileContext ctx) {
        List<Ast.CardDecl> out = new ArrayList<>();
        for (CardDeclContext c : ctx.cardDecl()) {
            // the parser counts code points
            String text = source.substring(source.offsetByCodePoints(0, c.getStart().getStartIndex()), source.offsetByCodePoints(0, c.getStop().getStopIndex() + 1));
            out.add(new Ast.CardDecl(pos(c), integer(c.INT()), string(c.STRING().getSymbol()),
                    members(c.member()), text));
        }
        return out;
    }

    private Ast.Pos pos(ParserRuleContext ctx) {
        return pos(ctx.getStart());
    }

    private Ast.Pos pos(Token t) {
        return new Ast.Pos(file, t.getLine(), t.getCharPositionInLine() + 1);
    }

    private static String string(Token t) {
        String s = t.getText();
        StringBuilder out = new StringBuilder();
        for (int i = 1; i < s.length() - 1; i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length() - 1) {
                char n = s.charAt(++i);
                out.append(n == 'n' ? '\n' : n);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String id(IdentContext ctx) {
        return ctx == null ? null : ctx.getText();
    }

    // ---- members ------------------------------------------------------------------------------------------------

    private List<Ast.Member> members(List<MemberContext> list) {
        List<Ast.Member> out = new ArrayList<>();
        for (MemberContext m : list) {
            out.add(member(m));
        }
        return out;
    }

    private Ast.Member member(MemberContext m) {
        Ast.Pos p = pos(m);
        return switch (m) {
            case TagsMemberContext c -> new Ast.Tags(p, c.ident().stream().map(AstBuilder::id).toList());
            case TraitsMemberContext c -> new Ast.Traits(p, c.trait().stream().map(this::trait).toList());
            case ModeMemberContext c -> new Ast.Mode(p,
                    c.BRACKET().stream().map(TerminalNode::getText).map(s -> s.substring(1, s.length() - 1).trim()).toList(),
                    c.label == null ? null : string(c.label), members(c.member()));
            case RepeatMemberContext c -> new Ast.Repeat(p, brackets(c.marks), c.label == null ? null : string(c.label), brackets(c.base),
                    c.blabel == null ? null : string(c.blabel), id(c.word), members(c.member()));
            case DraftMemberContext c -> new Ast.Draft(p, c.trait().stream().map(this::trait).toList(), members(c.member()));
            case RequiresMemberContext c -> new Ast.Requires(p, expr(c.expr()));
            case WhenMemberContext c -> new Ast.When(p, timing(c.timing()), c.expr() == null ? null : expr(c.expr()));
            case TargetMemberContext c -> new Ast.Target(p, id(c.name), id(c.type), opt(c.zone), opt(c.cond), c.SECRET() != null);
            case CostMemberContext c -> new Ast.Cost(p, block(c.block()));
            case EffectMemberContext c -> new Ast.Effect(p, block(c.block()));
            case TermsMemberContext c -> new Ast.Terms(p, block(c.block()));
            case PassesMemberContext c -> new Ast.Passes(p, block(c.block()));
            case ActMemberContext c -> new Ast.Act(p, id(c.kind), id(c.dir),
                    c.tname == null ? null : new Ast.Target(p, id(c.tname), id(c.ttype), null, opt(c.tcond), false),
                    c.block() == null ? null : block(c.block()));
            case ReplaceMemberContext c -> new Ast.Replace(p, timing(c.timing()));
            case LimitMemberContext c -> new Ast.Limit(p, integer(c.INT()), id(c.scope), id(c.subject), id(c.shared));
            case HoldingLimitMemberContext c -> new Ast.HoldingLimit(p, integer(c.INT()), id(c.tag));
            case StaticMemberContext c -> new Ast.Static(p, c.timing() == null ? null : timing(c.timing()),
                    c.expr() == null ? null : expr(c.expr()), block(c.block()));
            case TriggerMemberContext c -> new Ast.Trigger(p, timing(c.timing()), c.expr() == null ? null : expr(c.expr()), block(c.block()));
            case AbilityMemberContext c -> new Ast.Ability(p, c.label == null ? null : string(c.label), members(c.member()));
            case StrikeMemberContext c -> new Ast.Strike(p, c.label == null ? null : string(c.label), members(c.member()));
            case RangeMemberContext c -> new Ast.Range(p, id(c.ident()));
            case ByMemberContext c -> new Ast.By(p, expr(c.expr()));
            case RulingMemberContext c -> new Ast.Ruling(p, string(c.ref), c.note == null ? null : string(c.note));
            case NativeMemberContext c -> new Ast.Native(p, string(c.STRING().getSymbol()));
            default -> throw new IllegalStateException("unknown member " + m.getClass());
        };
    }

    private static List<String> brackets(List<Token> marks) {
        return marks.stream().map(Token::getText).map(s -> s.substring(1, s.length() - 1).trim()).toList();
    }

    private Ast.Trait trait(TraitContext t) {
        Ast.Pos p = pos(t);
        return switch (t.traitValue()) {
            case BracketTraitContext b -> {
                List<List<String>> groups = new ArrayList<>();
                List<String> group = new ArrayList<>();
                for (var child : b.children) {
                    if (child instanceof TerminalNode n && n.getSymbol().getType() == com.github.enerccio.vtes.dsl.grammar.VtesLexer.BRACKET) {
                        String s = n.getText();
                        group.add(s.substring(1, s.length() - 1).trim());
                    } else {
                        groups.add(List.copyOf(group));
                        group.clear();
                    }
                }
                groups.add(List.copyOf(group));
                yield new Ast.Trait(p, id(t.ident()), List.copyOf(groups), null);
            }
            case ExprTraitContext e -> new Ast.Trait(p, id(t.ident()), null, e.expr().stream().map(this::expr).toList());
            default -> throw new IllegalStateException("unknown trait value " + t.getClass());
        };
    }

    private Ast.Expr opt(ExprContext ctx) {
        return ctx == null ? null : expr(ctx);
    }

    private Ast.TimingRef timing(TimingContext ctx) {
        return new Ast.TimingRef(pos(ctx), id(ctx.ident()), args(ctx.args()));
    }

    // ---- statements ---------------------------------------------------------------------------------------------

    private Ast.Block block(BlockContext ctx) {
        List<Ast.Stmt> out = new ArrayList<>();
        for (StmtContext s : ctx.stmt()) {
            out.add(stmt(s));
        }
        return new Ast.Block(pos(ctx), out);
    }

    private Ast.Stmt stmt(StmtContext s) {
        Ast.Pos p = pos(s);
        return switch (s) {
            case CallStmtContext c -> new Ast.CallStmt(p, call(c.call()));
            case TogetherStmtContext c -> new Ast.Together(p, block(c.block()));
            case IfStatementContext c -> ifStmt(c.ifStmt());
            case ChooseStmtContext c -> new Ast.Choose(p, id(c.name), id(c.type), opt(c.zone), opt(c.cond), opt(c.who),
                    c.block() == null ? null : block(c.block()));
            case ForEachStmtContext c -> new Ast.ForEach(p, id(c.name), id(c.type), opt(c.zone), opt(c.cond), block(c.block()));
            case LetStmtContext c -> new Ast.Let(p, id(c.ident()), expr(c.expr()));
            case MayStmtContext c -> new Ast.May(p, opt(c.who), block(c.block()));
            case EitherStmtContext c -> new Ast.Either(p, opt(c.who), c.block().stream().map(this::block).toList());
            case LastingStmtContext c -> new Ast.Lasting(p, id(c.scope), block(c.block()));
            case OnStmtContext c -> new Ast.On(p, timing(c.timing()), c.expr() == null ? null : expr(c.expr()), block(c.block()));
            case GrantStmtContext c -> new Ast.Grant(p, c.label == null ? null : string(c.label), members(c.member()));
            default -> throw new IllegalStateException("unknown statement " + s.getClass());
        };
    }

    private Ast.If ifStmt(IfStmtContext c) {
        Ast.Block otherwise = null;
        if (c.otherwise != null) {
            otherwise = block(c.otherwise);
        } else if (c.elseIf != null) {
            Ast.If nested = ifStmt(c.elseIf);
            otherwise = new Ast.Block(nested.pos(), List.of(nested));
        }
        return new Ast.If(pos(c), expr(c.expr()), block(c.then), otherwise);
    }

    // ---- expressions --------------------------------------------------------------------------------------------

    private Ast.Call call(CallContext c) {
        return new Ast.Call(pos(c), id(c.ident()), args(c.args()));
    }

    private List<Ast.Arg> args(ArgsContext ctx) {
        if (ctx == null) {
            return List.of();
        }
        List<Ast.Arg> out = new ArrayList<>();
        for (ArgContext a : ctx.arg()) {
            out.add(new Ast.Arg(pos(a), id(a.name), expr(a.expr())));
        }
        return out;
    }

    private Ast.Expr expr(ExprContext e) {
        Ast.Pos p = pos(e);
        return switch (e) {
            case PrimaryExprContext c -> primary(c.primary());
            case MemberExprContext c -> new Ast.Access(p, expr(c.expr()), id(c.name), c.lp == null ? null : args(c.args()));
            case SignExprContext c -> c.op.getText().equals("+") ? expr(c.expr()) : new Ast.Unary(p, "-", expr(c.expr()));
            case MulExprContext c -> new Ast.Binary(p, c.op.getText(), expr(c.expr(0)), expr(c.expr(1)));
            case AddExprContext c -> new Ast.Binary(p, c.op.getText(), expr(c.expr(0)), expr(c.expr(1)));
            case CmpExprContext c -> new Ast.Binary(p, c.op.getText(), expr(c.expr(0)), expr(c.expr(1)));
            case InExprContext c -> new Ast.In(p, expr(c.expr(0)), c.expr().subList(1, c.expr().size()).stream().map(this::expr).toList());
            case NotExprContext c -> new Ast.Unary(p, "not", expr(c.expr()));
            case AndExprContext c -> new Ast.Binary(p, "and", expr(c.expr(0)), expr(c.expr(1)));
            case OrExprContext c -> new Ast.Binary(p, "or", expr(c.expr(0)), expr(c.expr(1)));
            default -> throw new IllegalStateException("unknown expression " + e.getClass());
        };
    }

    private Ast.Expr primary(PrimaryContext ctx) {
        Ast.Pos p = pos(ctx);
        return switch (ctx) {
            case IntLitContext c -> new Ast.IntLit(p, integer(c.INT()));
            case StringLitContext c -> new Ast.StrLit(p, string(c.STRING().getSymbol()));
            case TextLitContext c -> new Ast.StrLit(p, c.TEXT().getText().substring(3, c.TEXT().getText().length() - 3));
            case BoolLitContext c -> new Ast.BoolLit(p, c.getText().equals("true"));
            case BracketLitContext c -> new Ast.BracketLit(p, c.getText().substring(1, c.getText().length() - 1));
            case TagLitContext c -> new Ast.TagLit(p, id(c.ident()));
            case CallLitContext c -> new Ast.CallExpr(p, call(c.call()));
            case NameLitContext c -> new Ast.Name(p, id(c.ident()));
            case ParenExprContext c -> expr(c.expr());
            default -> throw new IllegalStateException("unknown primary " + ctx.getClass());
        };
    }
}
