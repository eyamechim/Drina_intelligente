package drina;

public final class StatistiquesServiceHolder implements org.omg.CORBA.portable.Streamable {
    public StatistiquesService value = null;

    public StatistiquesServiceHolder() { }

    public StatistiquesServiceHolder(StatistiquesService initialValue) { value = initialValue; }

    public void _read(org.omg.CORBA.portable.InputStream i) { value = StatistiquesServiceHelper.read(i); }

    public void _write(org.omg.CORBA.portable.OutputStream o) { StatistiquesServiceHelper.write(o, value); }

    public org.omg.CORBA.TypeCode _type() { return StatistiquesServiceHelper.type(); }
}
