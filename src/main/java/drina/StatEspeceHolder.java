package drina;

public final class StatEspeceHolder implements org.omg.CORBA.portable.Streamable {
    public StatEspece value = null;

    public StatEspeceHolder() { }

    public StatEspeceHolder(StatEspece initialValue) { value = initialValue; }

    public void _read(org.omg.CORBA.portable.InputStream i) { value = StatEspeceHelper.read(i); }

    public void _write(org.omg.CORBA.portable.OutputStream o) { StatEspeceHelper.write(o, value); }

    public org.omg.CORBA.TypeCode _type() { return StatEspeceHelper.type(); }
}
