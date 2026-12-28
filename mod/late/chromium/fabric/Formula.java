package chromium.fabric;

import com.bedrockk.molang.Expression;
import com.bedrockk.molang.ast.BinaryOpExpression;
import com.bedrockk.molang.ast.FuncCallExpression;
import com.bedrockk.molang.ast.NameExpression;
import com.bedrockk.molang.ast.NumberExpression;
import com.bedrockk.molang.ast.UnaryMinusExpression;
import com.bedrockk.molang.ast.UnaryPlusExpression;
import com.bedrockk.molang.ast.binaryop.DivideExpression;
import com.bedrockk.molang.ast.binaryop.MinusExpression;
import com.bedrockk.molang.ast.binaryop.PlusExpression;
import com.bedrockk.molang.ast.binaryop.PowExpression;
import com.bedrockk.molang.runtime.MoLangEnvironment;
import com.bedrockk.molang.runtime.MoLangRuntime;
import com.bedrockk.molang.runtime.MoParams;
import com.bedrockk.molang.runtime.MoScope;
import com.bedrockk.molang.runtime.struct.MoStruct;
import com.bedrockk.molang.runtime.struct.QueryStruct;
import com.bedrockk.molang.runtime.value.DoubleValue;
import com.bedrockk.molang.runtime.value.MoValue;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** An animation's formula, like "math.sin(q.anim_time * 90) * 5". Every bone of every Pokemon has some for every picture, and the
 * library looks up each name and wraps each number in objects each time. This is the same formula, made ready once: only numbers.
 * What it doesn't know stays with the library. */
public abstract class Formula {
	private static final Set<String> KNOWN = Set.of("sin", "cos", "abs", "sqrt", "floor", "ceil", "exp", "min", "max", "mod", "pow", "clamp", "lerp");

	public abstract double get(MoLangRuntime runtime);

	/** Whether the library has to be asked, which may want variables. */
	public boolean needsLibrary() {
		return false;
	}

	public boolean fixed() {
		return false;
	}

	public static Formula of(Expression e) {
		if (e instanceof NumberExpression) {
			return new Number(e.evaluate(new MoScope(), null).asDouble());
		}
		if (e instanceof UnaryPlusExpression u) {
			return of(u.getExpression());
		}
		if (e instanceof UnaryMinusExpression u) {
			return small(new Sum('n', of(u.getExpression()), null));
		}
		if (e instanceof BinaryOpExpression b) {
			char c = e instanceof MinusExpression ? '-' : e instanceof PowExpression ? '*' : e instanceof DivideExpression ? '/' : e instanceof PlusExpression ? '+' : ' ';
			if (c != ' ') {
				Formula l = of(b.getLeft()), r = of(b.getRight());
				// a plus can also join texts, so both sides have to be numbers for certain
				if (c != '+' || l.number() && r.number()) {
					return small(new Sum(c, l, r));
				}
			}
			return new Library(e);
		}
		if (e instanceof FuncCallExpression f && f.getName() instanceof NameExpression n) {
			List<String> names = n.getNames();
			if (names.size() == 2 && names.get(0).equals("math") && KNOWN.contains(names.get(1))) {
				int want = switch (names.get(1)) {
					case "min", "max", "mod", "pow" -> 2;
					case "clamp", "lerp" -> 3;
					default -> 1;
				};
				Formula[] args = new Formula[f.getArgs().length];
				boolean good = args.length >= want;
				for (int i = 0; i < args.length; i++) {
					args[i] = of(f.getArgs()[i]);
					good &= args[i].number();
				}
				if (good) {
					return small(new Maths(names.get(1), args));
				}
			}
			return f.getArgs().length == 0 ? name(e, names) : new Library(e);
		}
		if (e instanceof NameExpression n) {
			return name(e, n.getNames());
		}
		return new Library(e);
	}

	private static Formula name(Expression e, List<String> names) {
		return names.size() == 2 && names.get(0).equals("query") && names.get(1).equals("anim_time") ? new Time(e) : new Library(e);
	}

	/** One that never changes is worked out now. */
	private static Formula small(Formula f) {
		return f.fixed() ? new Number(f.get(null)) : f;
	}

	boolean number() {
		return true;
	}

	private static final class Number extends Formula {
		private final double value;

		Number(double value) {
			this.value = value;
		}

		@Override
		public double get(MoLangRuntime runtime) {
			return this.value;
		}

		@Override
		public boolean fixed() {
			return true;
		}
	}

	private static final class Time extends Formula {
		private final Library other;

		Time(Expression e) {
			this.other = new Library(e);
		}

		@Override
		public double get(MoLangRuntime runtime) {
			MoLangEnvironment env = runtime.getEnvironment();
			MoStruct query = env.getStructs().get("query");
			if (query instanceof QueryStruct q) {
				Function<MoParams, Object> f = q.functions.get("anim_time");
				if (f != null && f.apply(MoParams.EMPTY) instanceof DoubleValue v) {
					return v.value;
				}
			}
			return this.other.get(runtime);
		}
	}

	private static final class Library extends Formula {
		private final Expression e;

		Library(Expression e) {
			this.e = e;
		}

		@Override
		public double get(MoLangRuntime runtime) {
			MoValue v = this.e.evaluate(new MoScope(), runtime.getEnvironment());
			return v.asDouble();
		}

		@Override
		public boolean needsLibrary() {
			return true;
		}

		@Override
		boolean number() {
			return false;
		}
	}

	private static final class Sum extends Formula {
		private final char kind;
		private final Formula l, r;

		Sum(char kind, Formula l, Formula r) {
			this.kind = kind;
			this.l = l;
			this.r = r;
		}

		@Override
		public double get(MoLangRuntime runtime) {
			double a = this.l.get(runtime);
			switch (this.kind) {
				case '+':
					return a + this.r.get(runtime);
				case '-':
					return a - this.r.get(runtime);
				case '*':
					return a * this.r.get(runtime);
				case '/':
					return a / this.r.get(runtime);
				default:
					return -a;
			}
		}

		@Override
		public boolean needsLibrary() {
			return this.l.needsLibrary() || this.r != null && this.r.needsLibrary();
		}

		@Override
		public boolean fixed() {
			return this.l.fixed() && (this.r == null || this.r.fixed());
		}
	}

	private static final class Maths extends Formula {
		private final int kind;
		private final Formula[] a;

		Maths(String name, Formula[] a) {
			this.kind = List.of("sin", "cos", "abs", "sqrt", "floor", "ceil", "exp", "min", "max", "mod", "pow", "clamp", "lerp").indexOf(name);
			this.a = a;
		}

		@Override
		public double get(MoLangRuntime runtime) {
			double x = this.a[0].get(runtime);
			switch (this.kind) {
				case 0:
					return Math.sin(x * Math.PI / 180.0);
				case 1:
					return Math.cos(x * Math.PI / 180.0);
				case 2:
					return Math.abs(x);
				case 3:
					return Math.sqrt(x);
				case 4:
					return Math.floor(x);
				case 5:
					return Math.ceil(x);
				case 6:
					return Math.exp(x);
				case 7:
					return Math.min(x, this.a[1].get(runtime));
				case 8:
					return Math.max(x, this.a[1].get(runtime));
				case 9:
					return x % this.a[1].get(runtime);
				case 10:
					return Math.pow(x, this.a[1].get(runtime));
				case 11:
					double y = this.a[1].get(runtime);
					return Math.min(this.a[2].get(runtime), Math.max(x, y));
				default:
					double end = this.a[1].get(runtime), amount = Math.max(0.0, Math.min(1.0, this.a[2].get(runtime)));
					return x + (end - x) * amount;
			}
		}

		@Override
		public boolean needsLibrary() {
			for (Formula f : this.a) {
				if (f.needsLibrary()) {
					return true;
				}
			}
			return false;
		}

		@Override
		public boolean fixed() {
			for (Formula f : this.a) {
				if (!f.fixed()) {
					return false;
				}
			}
			return true;
		}
	}
}
