package drina;

abstract public class StatistiquesServiceHelper {
    private static String _id = "IDL:drina/StatistiquesService:1.0";

    public static void insert(org.omg.CORBA.Any a, StatistiquesService that) {
        org.omg.CORBA.portable.OutputStream out = a.create_output_stream();
        a.type(type());
        write(out, that);
        a.read_value(out.create_input_stream(), type());
    }

    public static StatistiquesService extract(org.omg.CORBA.Any a) { return narrow(a.extract_Object()); }

    private static org.omg.CORBA.TypeCode __typeCode = null;

    synchronized public static org.omg.CORBA.TypeCode type() {
        if (__typeCode == null) {
            __typeCode = org.omg.CORBA.ORB.init().create_interface_tc(id(), "StatistiquesService");
        }
        return __typeCode;
    }

    public static String id() { return _id; }

    public static StatistiquesService read(org.omg.CORBA.portable.InputStream istream) {
        return narrow(istream.read_Object(_StatistiquesServiceStub.class));
    }

    public static void write(org.omg.CORBA.portable.OutputStream ostream, StatistiquesService value) {
        ostream.write_Object((org.omg.CORBA.Object) value);
    }

    public static StatistiquesService narrow(org.omg.CORBA.Object obj) {
        if (obj == null) {
            return null;
        } else if (obj instanceof StatistiquesService) {
            return (StatistiquesService) obj;
        } else if (!obj._is_a(id())) {
            throw new org.omg.CORBA.BAD_PARAM();
        } else {
            org.omg.CORBA.portable.Delegate delegate = ((org.omg.CORBA.portable.ObjectImpl) obj)._get_delegate();
            _StatistiquesServiceStub stub = new _StatistiquesServiceStub();
            stub._set_delegate(delegate);
            return stub;
        }
    }

    public static StatistiquesService unchecked_narrow(org.omg.CORBA.Object obj) {
        if (obj == null) {
            return null;
        } else if (obj instanceof StatistiquesService) {
            return (StatistiquesService) obj;
        } else {
            org.omg.CORBA.portable.Delegate delegate = ((org.omg.CORBA.portable.ObjectImpl) obj)._get_delegate();
            _StatistiquesServiceStub stub = new _StatistiquesServiceStub();
            stub._set_delegate(delegate);
            return stub;
        }
    }
}
